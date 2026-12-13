package dev.krist.shieldremote.features

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import dev.krist.shieldremote.App
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Fallback that fires the sleep timer even if the process / foreground service was killed.
 * Uses an exact alarm when allowed, otherwise an inexact (but Doze-proof) alarm.
 */
object TimerAlarms {
    const val ACTION_FIRE = "dev.krist.shieldremote.SLEEP_TIMER_FIRE"

    private fun pi(context: Context) = PendingIntent.getBroadcast(
        context, 7714, Intent(context, SleepTimerReceiver::class.java).setAction(ACTION_FIRE),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    fun schedule(context: Context, endsAtWall: Long) {
        val am = context.getSystemService(AlarmManager::class.java) ?: return
        val exact = Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()
        runCatching {
            if (exact) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, endsAtWall, pi(context))
            else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, endsAtWall, pi(context))
        }.onFailure {
            runCatching { am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, endsAtWall, pi(context)) }
        }
    }

    fun cancel(context: Context) {
        runCatching { context.getSystemService(AlarmManager::class.java)?.cancel(pi(context)) }
    }
}

/** Alarm fired (or device rebooted): restore/fire the persisted timer. */
class SleepTimerReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val app = context.applicationContext as? App ?: return
        val c = app.controller
        c.trace("sleep timer: ${intent?.action ?: "?"} received")
        val hadTimer = c.sleepTimer.value.active
        c.restoreSleepTimer()
        if (c.sleepTimer.value.active || c.backgroundHoldNeeded() || c.sleepTimerFiring()) app.startKeepAliveService()
        if (hadTimer && c.sleepTimerFiring()) {
            // Keep the process alive until pause + sleep were sent, even if the service could not start.
            val pending = goAsync()
            CoroutineScope(Dispatchers.Main).launch {
                try {
                    withTimeoutOrNull(45_000) { c.awaitSleepTimerFire() }
                } finally {
                    pending.finish()
                }
            }
        }
    }
}
