package dev.krist.shieldremote

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.down
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.moveBy
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.up
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import dev.krist.shieldremote.proto.Remote
import dev.krist.shieldremote.ui.DPad
import dev.krist.shieldremote.ui.HOLD_MAX_MS
import dev.krist.shieldremote.ui.KeySink
import dev.krist.shieldremote.ui.TouchPad
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * D-pad arrows and touchpad swipes must behave like a physical remote key: a tap is one SHORT, a hold
 * puts the key down (START_LONG) and keeps it down until release (END_LONG), and leaving the screen
 * mid-hold always releases it.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class DpadHoldTest {
    @get:Rule val rule = createComposeRule()

    class Rec : KeySink {
        val log = java.util.Collections.synchronizedList(mutableListOf<String>())
        override fun short(code: Int) { log += "SHORT $code" }
        override fun down(code: Int) { log += "DOWN $code" }
        override fun up(code: Int) { log += "UP $code" }
        fun snapshot(): List<String> = synchronized(log) { log.toList() }
    }

    private var shown by mutableStateOf(true)
    private val UP = Remote.Key.DPAD_UP
    private val RIGHT = Remote.Key.DPAD_RIGHT

    @Composable private fun Pad(sink: KeySink) { Box(Modifier.testTag("d")) { DPad(sink, 240.dp) } }
    @Composable private fun Tp(sink: KeySink) { TouchPad(sink, Modifier.size(300.dp).testTag("t")) }

    private fun dispose() {
        rule.runOnIdle { shown = false }
        rule.runOnIdle { }
        rule.waitForIdle()
    }

    private fun assertPaired(log: List<String>) {
        var open = 0
        for (e in log) {
            if (e.startsWith("DOWN")) open++
            if (e.startsWith("UP")) open--
            assertTrue("END_LONG without START_LONG in $log", open >= 0)
        }
        assertEquals("every START_LONG has its END_LONG in $log", 0, open)
    }

    /** Point on the "up" segment of the D-pad. */
    private fun upArrow() = Offset(0.5f, 0.12f)

    @Test fun dpadTapIsOneShort() {
        val rec = Rec()
        rule.setContent { if (shown) Pad(rec) }
        rule.onNodeWithTag("d").performTouchInput { down(Offset(width * 0.5f, height * 0.12f)) }
        rule.mainClock.advanceTimeBy(100)
        rule.onNodeWithTag("d").performTouchInput { up() }
        rule.mainClock.advanceTimeBy(3000)
        assertEquals(listOf("SHORT $UP"), rec.snapshot())
    }

    @Test fun dpadHoldSendsStartLongThenEndLongOnRelease() {
        val rec = Rec()
        rule.setContent { if (shown) Pad(rec) }
        rule.onNodeWithTag("d").performTouchInput { down(Offset(width * 0.5f, height * 0.12f)) }
        rule.mainClock.advanceTimeBy(2000)
        assertEquals("held: SHORT, then key down, and no repeated SHORTs", listOf("SHORT $UP", "DOWN $UP"), rec.snapshot())
        rule.onNodeWithTag("d").performTouchInput { up() }
        rule.mainClock.advanceTimeBy(500)
        assertEquals(listOf("SHORT $UP", "DOWN $UP", "UP $UP"), rec.snapshot())
        assertPaired(rec.snapshot())
    }

    @Test fun dpadHoldThenScreenGoesAwayReleasesKey() {
        val rec = Rec()
        rule.setContent { if (shown) Pad(rec) }
        rule.onNodeWithTag("d").performTouchInput { down(Offset(width * 0.5f, height * 0.12f)) }
        rule.mainClock.advanceTimeBy(1500)
        assertTrue(rec.snapshot().contains("DOWN $UP"))
        dispose()
        rule.runOnIdle { }
        rule.mainClock.advanceTimeBy(3000)
        assertEquals(listOf("SHORT $UP", "DOWN $UP", "UP $UP"), rec.snapshot())
        assertPaired(rec.snapshot())
    }

    @Test fun dpadHeldForeverIsReleasedAfterCap() {
        val rec = Rec()
        rule.setContent { if (shown) Pad(rec) }
        rule.onNodeWithTag("d").performTouchInput { down(Offset(width * 0.5f, height * 0.12f)) }
        rule.mainClock.advanceTimeBy(HOLD_MAX_MS + 5000)
        assertEquals(listOf("SHORT $UP", "DOWN $UP", "UP $UP"), rec.snapshot())
        rule.onNodeWithTag("d").performTouchInput { up() }
        rule.mainClock.advanceTimeBy(500)
        assertEquals("no second END_LONG on release after the cap", listOf("SHORT $UP", "DOWN $UP", "UP $UP"), rec.snapshot())
    }

    @Test fun dpadCenterTapAndLongPressUnchanged() {
        val rec = Rec()
        rule.setContent { if (shown) Pad(rec) }
        rule.onNodeWithTag("d").performTouchInput { down(center) }
        rule.mainClock.advanceTimeBy(100)
        rule.onNodeWithTag("d").performTouchInput { up() }
        rule.mainClock.advanceTimeBy(600)
        assertEquals(listOf("SHORT ${Remote.Key.DPAD_CENTER}"), rec.snapshot())
    }

    @Test fun touchpadShortSwipeIsShortStepsOnly() {
        val rec = Rec()
        rule.setContent { if (shown) Tp(rec) }
        rule.onNodeWithTag("t").performTouchInput {
            down(center)
            moveBy(Offset(70f, 0f))
            up()
        }
        rule.mainClock.advanceTimeBy(1000)
        val log = rec.snapshot()
        assertTrue("one-step swipe stays SHORT: $log", log.isNotEmpty() && log.all { it == "SHORT $RIGHT" })
    }

    @Test fun touchpadLongSwipeHoldsDirectionAndReleasesOnLift() {
        val rec = Rec()
        rule.setContent { if (shown) Tp(rec) }
        rule.onNodeWithTag("t").performTouchInput {
            down(center)
            moveBy(Offset(70f, 0f))
            moveBy(Offset(70f, 0f))
            moveBy(Offset(70f, 0f))
        }
        rule.mainClock.advanceTimeBy(50)
        val during = rec.snapshot()
        assertEquals("first step SHORT, then RIGHT held down: $during", listOf("SHORT $RIGHT", "DOWN $RIGHT"), during)
        rule.onNodeWithTag("t").performTouchInput { up() }
        rule.mainClock.advanceTimeBy(1000)
        assertEquals(listOf("SHORT $RIGHT", "DOWN $RIGHT", "UP $RIGHT"), rec.snapshot())
        assertPaired(rec.snapshot())
    }

    @Test fun touchpadSwipeThatRestsReleasesHeldDirection() {
        val rec = Rec()
        rule.setContent { if (shown) Tp(rec) }
        rule.onNodeWithTag("t").performTouchInput {
            down(center)
            moveBy(Offset(70f, 0f))
            moveBy(Offset(70f, 0f))
        }
        rule.mainClock.advanceTimeBy(1000) // finger resting
        assertEquals(listOf("SHORT $RIGHT", "DOWN $RIGHT", "UP $RIGHT"), rec.snapshot())
        rule.onNodeWithTag("t").performTouchInput { moveBy(Offset(70f, 0f)); up() }
        rule.mainClock.advanceTimeBy(1000)
        assertPaired(rec.snapshot())
        assertEquals("UP $RIGHT", rec.snapshot().last())
    }

    @Test fun touchpadSwipeThenScreenGoesAwayReleasesKey() {
        val rec = Rec()
        rule.setContent { if (shown) Tp(rec) }
        rule.onNodeWithTag("t").performTouchInput {
            down(center)
            moveBy(Offset(70f, 0f))
            moveBy(Offset(70f, 0f))
        }
        rule.mainClock.advanceTimeBy(50)
        assertTrue(rec.snapshot().contains("DOWN $RIGHT"))
        dispose()
        rule.mainClock.advanceTimeBy(2000)
        assertPaired(rec.snapshot())
        assertEquals("UP $RIGHT", rec.snapshot().last())
    }

    @Test fun touchpadTapIsOk() {
        val rec = Rec()
        rule.setContent { if (shown) Tp(rec) }
        rule.onNodeWithTag("t").performTouchInput { down(center); up() }
        rule.mainClock.advanceTimeBy(1000)
        assertEquals(listOf("SHORT ${Remote.Key.DPAD_CENTER}"), rec.snapshot())
    }
}
