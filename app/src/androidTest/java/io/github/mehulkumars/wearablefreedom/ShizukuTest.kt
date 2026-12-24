package io.github.mehulkumars.wearablefreedom

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.mehulkumars.wearablefreedom.switcher.ShizukuCalls
import io.github.mehulkumars.wearablefreedom.switcher.ShizukuState
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Needs Shizuku running with permission for this app, which scripts/ci-emulator.sh arranges. */
@RunWith(AndroidJUnit4::class)
class ShizukuTest {
    private val shizuku = ShizukuCalls(InstrumentationRegistry.getInstrumentation().targetContext)
    private val device = "00:11:22:33:44:66"

    @Test
    fun movesTheSwitch() = runBlocking {
        assertEquals(ShizukuState.READY, shizuku.settledState())
        shizuku.use { switch ->
            assertTrue(switch.set(device, false))
            assertFalse(switch.read(arrayOf(device)).single())
        }
        // A second visit starts a new process, so the position has to come from Android.
        shizuku.use { switch ->
            assertFalse(switch.read(arrayOf(device)).single())
            assertTrue(switch.set(device, true))
            assertTrue(switch.read(arrayOf(device)).single())
        }
    }
}
