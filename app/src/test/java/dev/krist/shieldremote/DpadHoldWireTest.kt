package dev.krist.shieldremote

import android.os.Looper
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.down
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.moveBy
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.up
import androidx.compose.ui.unit.dp
import dev.krist.shieldremote.ui.DPad
import dev.krist.shieldremote.ui.KeySink
import dev.krist.shieldremote.ui.TouchPad
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.LooperMode
import java.io.File

/**
 * End to end through the real D-pad / touchpad UI, the real [RemoteController] and TLS to the mock TV:
 * checks the mock TV's protocol log for tap = SHORT, hold = SHORT, START_LONG ... END_LONG, and leaving
 * the app mid-hold = END_LONG. Runs only when MOCKTV_DIR is set.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
@LooperMode(LooperMode.Mode.PAUSED)
class DpadHoldWireTest {
    @get:Rule val rule = createComposeRule()
    private val dir = System.getenv("MOCKTV_DIR")
    private var shown by mutableStateOf(true)
    private var touchpad by mutableStateOf(false)

    private fun waitUntil(ms: Long, cond: () -> Boolean) {
        val end = System.currentTimeMillis() + ms
        while (System.currentTimeMillis() < end) {
            org.robolectric.Shadows.shadowOf(Looper.getMainLooper()).idle()
            if (cond()) return
            Thread.sleep(50)
        }
    }

    /** Lets real time pass while the Compose clock (delays) advances and the main looper runs. */
    private fun realWait(ms: Long) {
        val end = System.currentTimeMillis() + ms
        while (System.currentTimeMillis() < end) {
            rule.mainClock.advanceTimeBy(50)
            org.robolectric.Shadows.shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(50)
        }
    }

    private fun keysSince(logFile: File, before: Int, name: String): List<String> =
        logFile.readText().drop(before).lines().filter { it.contains("remote_key_inject") && it.contains(name) }
            .map { Regex("direction: (\\w+)").find(it)!!.groupValues[1] }

    @Test fun dpadAndTouchpadHoldsOnTheWire() {
        assumeTrue(dir != null)
        val logFile = File(dir, "mocktv.log")
        val c = RemoteController(RuntimeEnvironment.getApplication())
        runBlocking {
            c.beginPairing("127.0.0.1")
            Thread.sleep(300)
            c.finishPairing(File(dir, "code.txt").readText().trim(), "127.0.0.1", "Mock TV", null)
        }
        c.onForeground()
        waitUntil(15_000) { c.state.value.link == Link.CONNECTED }
        assertEquals(Link.CONNECTED, c.state.value.link)

        val sink = object : KeySink {
            override fun short(code: Int) = c.key(code)
            override fun down(code: Int) = c.keyDown(code)
            override fun up(code: Int) = c.keyUp(code)
        }

        // ---- D-pad
        var before = logFile.readText().length
        rule.setContent { if (shown) { if (touchpad) TouchPad(sink, Modifier.size(300.dp).testTag("t")) else Box(Modifier.testTag("d")) { DPad(sink, 240.dp) } } }
        val upArrow = { w: Int, h: Int -> Offset(w * 0.5f, h * 0.12f) }

        rule.onNodeWithTag("d").performTouchInput { down(upArrow(width, height)) }
        realWait(100)
        rule.onNodeWithTag("d").performTouchInput { up() }
        realWait(600)

        rule.onNodeWithTag("d").performTouchInput { down(upArrow(width, height)) }
        realWait(1500)
        rule.onNodeWithTag("d").performTouchInput { up() }
        realWait(600)

        rule.onNodeWithTag("d").performTouchInput { down(upArrow(width, height)) }
        realWait(1200)
        c.onBackground() // leaving the app while the arrow is still held
        realWait(400)
        rule.onNodeWithTag("d").performTouchInput { up() }
        realWait(800)
        val dpad = keysSince(logFile, before, "DPAD_UP")
        println("D-pad on wire: $dpad")
        println("trace: " + c.trace.value.filter { it.contains("key") || it.contains("releasing") })
        c.onForeground()
        waitUntil(10_000) { c.state.value.link == Link.CONNECTED }

        // ---- touchpad
        rule.runOnIdle { touchpad = true }
        rule.waitForIdle()
        before = logFile.readText().length
        rule.onNodeWithTag("t").performTouchInput {
            down(center)
            moveBy(Offset(80f, 0f)); moveBy(Offset(80f, 0f)); moveBy(Offset(80f, 0f))
        }
        realWait(150)
        rule.onNodeWithTag("t").performTouchInput { up() }
        realWait(1200)
        val tp = keysSince(logFile, before, "DPAD_RIGHT")
        println("Touchpad swipe on wire: $tp")

        assertEquals("tap SHORT; hold SHORT START_LONG END_LONG; leave mid-hold releases", listOf("SHORT", "SHORT", "START_LONG", "END_LONG", "SHORT", "START_LONG", "END_LONG"), dpad.take(7))
        assertTrue("nothing held after: $dpad", dpad.drop(7).all { it == "END_LONG" })
        assertEquals("swipe: first step SHORT, then held, released on lift", listOf("SHORT", "START_LONG", "END_LONG"), tp)
    }
}
