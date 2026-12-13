package dev.krist.shieldremote

import dev.krist.shieldremote.features.SleepTimer
import dev.krist.shieldremote.features.SleepTimerExpiry
import dev.krist.shieldremote.features.SleepTimerState
import dev.krist.shieldremote.features.TimerStep
import dev.krist.shieldremote.proto.Remote
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SleepTimerTest {
    private val t0 = 1_000_000L

    @Test fun presetsAreTheRequestedOnes() = assertEquals(listOf(15, 30, 45, 60, 90), SleepTimer.PRESETS)

    @Test fun startSchedulesEndAtNowPlusMinutes() {
        val s = SleepTimer.start(30, t0)
        assertTrue(s.active)
        assertEquals(t0 + 30 * 60_000L, s.endsAt)
        assertEquals(30 * 60_000L, s.remainingMs(t0))
        assertEquals(10 * 60_000L, s.remainingMs(t0 + 20 * 60_000L))
        assertFalse(s.expired(t0 + 29 * 60_000L))
        assertTrue(s.expired(t0 + 30 * 60_000L))
    }

    @Test fun customMinutesAreClamped() {
        assertEquals(t0 + 60_000L, SleepTimer.start(0, t0).endsAt)
        assertEquals(t0 + SleepTimer.MAX_MINUTES * 60_000L, SleepTimer.start(99_999, t0).endsAt)
        assertEquals(t0 + 7 * 60_000L, SleepTimer.start(7, t0).endsAt)
    }

    @Test fun extendAddsFifteenMinutesToRemaining() {
        val s = SleepTimer.start(15, t0)
        val e = SleepTimer.extend(s, t0 + 5 * 60_000L)
        assertEquals(t0 + 30 * 60_000L, e.endsAt)
        assertEquals(30 * 60_000L, e.totalMs)
    }

    @Test fun extendOnInactiveIsNoOp() = assertEquals(SleepTimerState(), SleepTimer.extend(SleepTimerState(), t0))

    @Test fun cancelClears() {
        val c = SleepTimer.cancel()
        assertFalse(c.active)
        assertFalse(c.expired(Long.MAX_VALUE))
    }

    @Test fun expiryPausesThenSleepsWhenAwakeOrUnknown() {
        assertEquals(listOf(TimerStep.PAUSE, TimerStep.SLEEP), SleepTimerExpiry.plan(true))
        assertEquals(listOf(TimerStep.PAUSE, TimerStep.SLEEP), SleepTimerExpiry.plan(null))
    }

    @Test fun expiryDoesNothingWhenAlreadyAsleep() = assertEquals(emptyList<TimerStep>(), SleepTimerExpiry.plan(false))

    @Test fun keyCodesAreExplicitPauseAndSleep() {
        assertEquals(127, Remote.Key.MEDIA_PAUSE)
        assertEquals(126, Remote.Key.MEDIA_PLAY)
        assertEquals(223, Remote.Key.SLEEP)
    }

    @Test fun remainingFormat() {
        assertEquals("30:00", SleepTimer.formatRemaining(30 * 60_000L))
        assertEquals("0:01", SleepTimer.formatRemaining(1))
        assertEquals("0:00", SleepTimer.formatRemaining(0))
        assertEquals("1:02:03", SleepTimer.formatRemaining((3600 + 123) * 1000L))
    }
}
