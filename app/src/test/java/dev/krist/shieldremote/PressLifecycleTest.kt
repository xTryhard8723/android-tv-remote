package dev.krist.shieldremote

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.down
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.up
import androidx.compose.ui.unit.dp
import dev.krist.shieldremote.proto.Remote
import dev.krist.shieldremote.ui.Hold
import dev.krist.shieldremote.ui.KeySink
import dev.krist.shieldremote.ui.REPEAT_MAX_MS
import dev.krist.shieldremote.ui.remoteKey
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Press state machine vs. the screen going away (leaving the app / activity destroyed) mid-press.
 * Volume buttons use [Hold.REPEAT], which only ever sends SHORT presses: a tap, even followed by the
 * app closing, never produces START_LONG, so the TV can never be left with a held volume key.
 * Long-press buttons (Back / Home / Menu / OK) must always pair START_LONG with END_LONG.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class PressLifecycleTest {
    @get:Rule val rule = createComposeRule()

    class Rec : KeySink {
        val log = java.util.Collections.synchronizedList(mutableListOf<String>())
        override fun short(code: Int) { log += "SHORT $code" }
        override fun down(code: Int) { log += "DOWN $code" }
        override fun up(code: Int) { log += "UP $code" }
        fun snapshot(): List<String> = synchronized(log) { log.toList() }
    }

    private var shown by mutableStateOf(true)

    @Composable private fun Btn(code: Int, hold: Hold, sink: KeySink) {
        val view = LocalView.current
        val scope = rememberCoroutineScope()
        Box(Modifier.size(80.dp).testTag("b").remoteKey(code, hold, sink, view, scope) {})
    }

    /** Removes the button from the composition (like the screen going away) and lets Compose apply it. */
    private fun disposeButton() {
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

    @Test fun volumeTapThenDisposeSendsOneShort() {
        val rec = Rec()
        rule.setContent { if (shown) Btn(Remote.Key.VOLUME_DOWN, Hold.REPEAT, rec) }
        rule.onNodeWithTag("b").performTouchInput { down(center) }
        rule.mainClock.advanceTimeBy(80)
        rule.onNodeWithTag("b").performTouchInput { up() }
        rule.mainClock.advanceTimeBy(50)
        disposeButton()
        rule.mainClock.advanceTimeBy(3000)
        rule.runOnIdle { }
        assertEquals(listOf("SHORT ${Remote.Key.VOLUME_DOWN}"), rec.snapshot())
    }

    @Test fun volumeHeldThenDisposeStopsRepeatingWithShortsOnly() {
        val rec = Rec()
        rule.setContent { if (shown) Btn(Remote.Key.VOLUME_DOWN, Hold.REPEAT, rec) }
        rule.onNodeWithTag("b").performTouchInput { down(center) }
        rule.mainClock.advanceTimeBy(1200)
        disposeButton()
        rule.runOnIdle { shown = true } // another frame, so any pending coroutine continuation runs
        val afterDispose = rec.snapshot().size
        rule.mainClock.advanceTimeBy(5000)
        rule.runOnIdle { }
        assertEquals("no repeats after the button left the screen", afterDispose, rec.snapshot().size)
        assertTrue(rec.snapshot().all { it == "SHORT ${Remote.Key.VOLUME_DOWN}" })
        assertTrue(afterDispose in 2..20)
    }

    @Test fun volumeHeldForeverIsCapped() {
        val rec = Rec()
        rule.setContent { if (shown) Btn(Remote.Key.VOLUME_UP, Hold.REPEAT, rec) }
        rule.onNodeWithTag("b").performTouchInput { down(center) }
        rule.mainClock.advanceTimeBy(REPEAT_MAX_MS + 10_000)
        val n = rec.snapshot().size
        rule.mainClock.advanceTimeBy(5000)
        assertEquals("repeat stops after REPEAT_MAX_MS", n, rec.snapshot().size)
        assertTrue("bounded burst, got $n", n <= (REPEAT_MAX_MS / 40) + 2)
    }

    @Test fun longPressHeldThenDisposeStillSendsEndLong() {
        val rec = Rec()
        rule.setContent { if (shown) Btn(Remote.Key.HOME, Hold.LONG_PRESS, rec) }
        rule.onNodeWithTag("b").performTouchInput { down(center) }
        rule.mainClock.advanceTimeBy(900)
        assertEquals(listOf("DOWN ${Remote.Key.HOME}"), rec.snapshot())
        disposeButton()
        rule.runOnIdle { shown = true }
        rule.waitForIdle()
        assertEquals(listOf("DOWN ${Remote.Key.HOME}", "UP ${Remote.Key.HOME}"), rec.snapshot())
        assertPaired(rec.snapshot())
    }

    @Test fun longPressHeldThenReleaseSendsEndLong() {
        val rec = Rec()
        rule.setContent { if (shown) Btn(Remote.Key.HOME, Hold.LONG_PRESS, rec) }
        rule.onNodeWithTag("b").performTouchInput { down(center) }
        rule.mainClock.advanceTimeBy(900)
        rule.onNodeWithTag("b").performTouchInput { up() }
        rule.mainClock.advanceTimeBy(500)
        assertEquals(listOf("DOWN ${Remote.Key.HOME}", "UP ${Remote.Key.HOME}"), rec.snapshot())
    }

    @Test fun tapOnLongPressButtonSendsShortOnly() {
        val rec = Rec()
        rule.setContent { if (shown) Btn(Remote.Key.BACK, Hold.LONG_PRESS, rec) }
        rule.onNodeWithTag("b").performTouchInput { down(center) }
        rule.mainClock.advanceTimeBy(80)
        rule.onNodeWithTag("b").performTouchInput { up() }
        rule.mainClock.advanceTimeBy(500)
        assertEquals(listOf("SHORT ${Remote.Key.BACK}"), rec.snapshot())
    }
}
