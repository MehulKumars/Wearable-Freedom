package io.github.mehulkumars.wearablefreedom.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.inspector.WindowInspector
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.Density
import androidx.core.graphics.withTranslation
import io.github.mehulkumars.wearablefreedom.rules.Action
import io.github.mehulkumars.wearablefreedom.rules.CallRule
import io.github.mehulkumars.wearablefreedom.rules.Rule
import io.github.mehulkumars.wearablefreedom.rules.Setup
import io.github.mehulkumars.wearablefreedom.rules.Shade
import io.github.mehulkumars.wearablefreedom.rules.Trigger
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule as TestRule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Draws and uses every screen with a made-up phone, and keeps pictures for a person to look at. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w412dp-h892dp-xhdpi")
class ScreenTest {
    @get:TestRule
    val compose = createComposeRule()

    private fun show(
        state: UiState = Samples.state,
        actions: Actions = Actions(),
        tab: Tab = Tab.DEVICES,
        draft: Rule? = null,
        shade: Shade = Shade.LIGHT,
        textSize: Float = 1f,
    ) = compose.setContent {
        val density = LocalDensity.current
        CompositionLocalProvider(LocalDensity provides Density(density.density, textSize)) {
            AppTheme(shade) { AppScreen(state, actions, tab, draft) }
        }
    }

    private fun picture(name: String) {
        compose.waitForIdle()
        // Sheets and dialogs are windows of their own, on top of the first one.
        val windows = WindowInspector.getGlobalWindowViews()
        val bitmap = Bitmap.createBitmap(windows.first().width, windows.first().height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        compose.runOnUiThread {
            for (window in windows) {
                val place = IntArray(2).also(window::getLocationOnScreen)
                canvas.withTranslation(place[0].toFloat(), place[1].toFloat()) { window.draw(this) }
            }
        }
        val folder = File("build/pictures").apply { mkdirs() }
        File(folder, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test
    fun devices() {
        show()
        compose.onNodeWithText("Calls go to\nOnePlus Bullets").assertIsDisplayed()
        compose.onNodeWithText("Next after OnePlus Bullets").assertIsDisplayed()
        picture("01-devices")
    }

    @Test
    fun devicesAtNight() {
        show(Samples.quietWatch, shade = Shade.DARK)
        compose.onNodeWithText("Never takes calls").assertIsDisplayed()
        picture("02-devices-dark")
    }

    @Test
    fun devicesWithLargeText() {
        show(textSize = 1.6f)
        picture("03-devices-large")
    }

    @Test
    @Config(qualifiers = "w920dp-h500dp-xhdpi")
    fun devicesOnAWideScreen() {
        show()
        picture("04-devices-wide")
    }

    @Test
    fun draggingChangesTheOrder() {
        var order: List<String>? = null
        show(actions = Actions(setOrder = { order = it }))
        compose.onNodeWithContentDescription("Move OnePlus Bullets", useUnmergedTree = true).performTouchInput {
            down(center)
            repeat(12) { moveBy(androidx.compose.ui.geometry.Offset(0f, 20f)) }
        }
        picture("05-dragging")
        compose.onNodeWithContentDescription("Move OnePlus Bullets", useUnmergedTree = true).performTouchInput { up() }
        compose.waitForIdle()
        assertEquals(listOf(Samples.WATCH, Samples.EARPHONES, Samples.CAR), order)
    }

    @Test
    fun oneDevice() {
        var chosen: Pair<String, CallRule>? = null
        show(actions = Actions(setCalls = { address, rule -> chosen = address to rule }))
        compose.onNodeWithText("Redmi Watch 5 Active").performClick()
        compose.waitForIdle()
        picture("06-device")
        compose.onNodeWithText("Never takes calls").performScrollTo().performClick()
        assertEquals(Samples.WATCH to CallRule.NEVER, chosen)
        compose.onNodeWithText("Never miss Redmi Watch 5 Active").performScrollTo()
        picture("07-device-below")
    }

    @Test
    fun rules() {
        show(tab = Tab.RULES)
        compose.onNodeWithText("Car first").assertIsDisplayed()
        picture("08-rules")
    }

    @Test
    fun rulesAtNight() {
        show(tab = Tab.RULES, shade = Shade.DARK)
        picture("09-rules-dark")
    }

    @Test
    fun firstRule() {
        show(Samples.state.copy(setup = Samples.setup.copy(rules = emptyList())), tab = Tab.RULES)
        picture("10-no-rules")
        compose.onNodeWithText("Quieter at night").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Set music volume to 30%").assertIsDisplayed()
    }

    @Test
    fun editRule() {
        var saved: Rule? = null
        show(actions = Actions(saveRule = { saved = it }), tab = Tab.RULES, draft = Samples.night)
        picture("11-editor")
        compose.onNodeWithText("Set music volume to 35%").performClick()
        compose.waitForIdle()
        picture("12-editor-open")
        compose.onNodeWithText("Ringing").performScrollTo().performClick()
        compose.onNodeWithText("Set ring volume to 35%").assertExists()
        compose.onNodeWithText("Save rule").performClick()
        assertEquals(Action.Music(play = true), saved?.actions?.last())
        assertTrue(saved?.actions?.first().toString().contains("RING"))
    }

    @Test
    fun newRuleFromNothing() {
        var saved: Rule? = null
        show(actions = Actions(saveRule = { saved = it }), tab = Tab.RULES)
        compose.onNodeWithText("New rule").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Save rule").assertIsNotEnabled()
        picture("13-new-rule")
        compose.onNodeWithText("Any device").performClick()
        compose.onNodeWithText("Add something to do").performScrollTo().performClick()
        compose.waitForIdle()
        picture("14-what-to-do")
        compose.onNodeWithText("Remind me").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNode(hasText("What should it say?") and hasSetTextAction()).performTextInput("Hello")
        compose.onNodeWithText("Save rule").performClick()
        assertEquals(Trigger.Connects("*"), saved?.trigger)
        assertEquals(listOf(Action.Remind("Hello")), saved?.actions)
    }

    @Test
    fun history() {
        show(tab = Tab.HISTORY)
        picture("15-history")
    }

    @Test
    fun settings() {
        show(tab = Tab.SETTINGS)
        picture("16-settings")
        compose.onAllNodesWithText("Put everything back").onLast().performScrollTo()
        picture("17-settings-below")
    }

    @Test
    fun settingsAtNight() {
        show(tab = Tab.SETTINGS, shade = Shade.DARK)
        picture("18-settings-dark")
    }

    @Test
    fun linking() {
        var linked: Pair<String, Boolean>? = null
        show(Samples.state.copy(way = Way.CAN_LINK, setup = Setup(), history = emptyList()), Actions(link = { address, asWatch -> linked = address to asWatch }))
        picture("19-link")
        compose.onAllNodesWithText("Link Redmi Watch 5 Active").onFirst().performScrollTo().performClick()
        assertEquals(Samples.WATCH to true, linked)
    }

    @Test
    fun welcome() {
        show(UiState(loaded = true, allowed = false))
        picture("20-welcome")
    }
}
