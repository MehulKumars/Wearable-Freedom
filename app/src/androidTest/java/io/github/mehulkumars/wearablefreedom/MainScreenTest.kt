package io.github.mehulkumars.wearablefreedom

import android.graphics.Bitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.mehulkumars.wearablefreedom.devices.DeviceKind
import io.github.mehulkumars.wearablefreedom.devices.PairedDevice
import io.github.mehulkumars.wearablefreedom.rules.CallRule
import io.github.mehulkumars.wearablefreedom.switcher.ShizukuState
import io.github.mehulkumars.wearablefreedom.ui.Actions
import io.github.mehulkumars.wearablefreedom.ui.AppTheme
import io.github.mehulkumars.wearablefreedom.ui.DeviceRow
import io.github.mehulkumars.wearablefreedom.ui.MainScreen
import io.github.mehulkumars.wearablefreedom.ui.ScreenState
import io.github.mehulkumars.wearablefreedom.ui.Way
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** Draws the screen with made-up devices, uses it, and keeps pictures for a person to look at. */
@RunWith(AndroidJUnit4::class)
class MainScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val watch = PairedDevice("AA:AA:AA:AA:AA:AA", "Redmi Watch 5 Active", DeviceKind.WATCH, connected = true)
    private val earphones = PairedDevice("BB:BB:BB:BB:BB:BB", "OnePlus Bullets", DeviceKind.EARPHONES, connected = true)
    private val car = PairedDevice("CC:CC:CC:CC:CC:CC", "Car", DeviceKind.CAR, connected = false)

    private fun state(watchRule: CallRule, byHand: Boolean? = null, shizuku: ShizukuState = ShizukuState.READY) =
        ScreenState(
            shizuku = shizuku,
            devices = listOf(
                DeviceRow(earphones, CallRule.ALWAYS),
                DeviceRow(watch, watchRule, byHand),
                DeviceRow(car, CallRule.LEAVE_ALONE),
            ),
            loaded = true,
        )

    @Test
    fun rulesInPlace() {
        compose.setContent { AppTheme(dark = false) { MainScreen(state(CallRule.WHEN_FREE), Actions()) } }
        compose.onNodeWithText("Takes calls when it is alone").assertExists()
        picture("1-rules")
    }

    @Test
    fun rulesInPlaceDark() {
        compose.setContent { AppTheme(dark = true) { MainScreen(state(CallRule.NEVER), Actions()) } }
        picture("2-rules-dark")
    }

    @Test
    fun switchByHand() {
        var done: Pair<String, Boolean>? = null
        compose.setContent {
            AppTheme(dark = false) {
                MainScreen(
                    state(CallRule.NEVER, byHand = false, shizuku = ShizukuState.NOT_INSTALLED)
                        .copy(way = Way.Switches),
                    Actions(doneByHand = { address, on -> done = address to on }),
                )
            }
        }
        picture("3-by-hand")
        compose.onNodeWithText("I have done this").performClick()
        assertEquals(watch.address to false, done)
    }

    @Test
    fun chooseRule() {
        var chosen: Pair<String, CallRule>? = null
        compose.setContent {
            AppTheme(dark = false) {
                MainScreen(state(CallRule.LEAVE_ALONE), Actions(setRule = { address, rule -> chosen = address to rule }))
            }
        }
        compose.onAllNodesWithText("Change")[1].performClick()
        compose.waitForIdle()
        save(compose.onNode(isDialog()).captureToImage().asAndroidBitmap(), "4-choose")
        compose.onAllNodesWithText("Never takes calls").onFirst().performClick()
        assertEquals(watch.address to CallRule.NEVER, chosen)
    }

    @Test
    fun linkWatch() {
        var linked: String? = null
        compose.setContent {
            AppTheme(dark = false) {
                MainScreen(
                    state(CallRule.WHEN_FREE).copy(way = Way.CanLink(listOf(watch))),
                    Actions(linkWatch = { linked = it }),
                )
            }
        }
        picture("6-link")
        compose.onNodeWithText("Link Redmi Watch 5 Active").performClick()
        assertEquals(watch.address, linked)
    }

    @Test
    fun permissionNeeded() {
        compose.setContent { AppTheme(dark = false) { MainScreen(ScreenState(allowed = false), Actions()) } }
        picture("5-permission")
    }

    private fun picture(name: String) = save(compose.onRoot().captureToImage().asAndroidBitmap(), name)

    private fun save(bitmap: Bitmap, name: String) {
        val folder = InstrumentationRegistry.getInstrumentation().targetContext.getExternalFilesDir("pictures")
        File(folder, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
