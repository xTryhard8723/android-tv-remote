package dev.krist.shieldremote.features

/**
 * Universal (time-based) sleep timer state. Pure Kotlin so it is unit-testable.
 * [endsAt] is wall-clock millis (System.currentTimeMillis) so it survives process death; 0 = no timer.
 */
data class SleepTimerState(val endsAt: Long = 0L, val totalMs: Long = 0L) {
    val active: Boolean get() = endsAt > 0L
    fun remainingMs(now: Long): Long = if (active) (endsAt - now).coerceAtLeast(0L) else 0L
    fun expired(now: Long): Boolean = active && now >= endsAt
}

object SleepTimer {
    val PRESETS = listOf(15, 30, 45, 60, 90)
    const val MIN_MINUTES = 1
    const val MAX_MINUTES = 12 * 60
    const val EXTEND_MINUTES = 15

    fun start(minutes: Int, now: Long): SleepTimerState {
        val m = minutes.coerceIn(MIN_MINUTES, MAX_MINUTES)
        val ms = m * 60_000L
        return SleepTimerState(endsAt = now + ms, totalMs = ms)
    }

    /** Adds [minutes] to the remaining time (or starts from now if it already expired but hasn't fired). */
    fun extend(s: SleepTimerState, now: Long, minutes: Int = EXTEND_MINUTES): SleepTimerState {
        if (!s.active) return s
        val add = minutes.coerceIn(1, MAX_MINUTES) * 60_000L
        val base = maxOf(s.endsAt, now)
        return SleepTimerState(endsAt = base + add, totalMs = s.totalMs + add)
    }

    fun cancel(): SleepTimerState = SleepTimerState()

    /** "42:10", or "1:02:10" for an hour or more. Rounds up so 0:01 shows until it fires. */
    fun formatRemaining(ms: Long): String {
        val total = (ms + 999) / 1000
        val h = total / 3600; val m = (total % 3600) / 60; val s = total % 60
        return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
    }
}

/** What the timer does when it expires. */
enum class TimerStep { PAUSE, SLEEP }

object SleepTimerExpiry {
    /**
     * Keys to send at expiry, in order: MEDIA_PAUSE (explicit pause, never a toggle) then KEYCODE_SLEEP.
     * If the TV already reports asleep (isOn == false) nothing is sent, so it is never woken.
     * Unknown power state (isOn == null) is treated as awake: SLEEP never turns a sleeping TV on.
     */
    fun plan(isOn: Boolean?): List<TimerStep> = if (isOn == false) emptyList() else listOf(TimerStep.PAUSE, TimerStep.SLEEP)
}
