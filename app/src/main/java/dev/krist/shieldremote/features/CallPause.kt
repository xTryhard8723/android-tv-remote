package dev.krist.shieldremote.features

/** Phone call states, decoupled from TelephonyManager constants. */
enum class CallState { IDLE, RINGING, OFFHOOK }

enum class CallAction { NONE, PAUSE, PLAY }

/**
 * Pause-on-incoming-call logic. Pauses once per call (RINGING or OFFHOOK, e.g. an outgoing call),
 * and resumes only if it paused the TV itself and "Resume after call" is on.
 */
class CallPauseLogic {
    var pausedByUs: Boolean = false
        private set

    fun onCallState(
        state: CallState,
        enabled: Boolean,
        resumeAfterCall: Boolean,
        connected: Boolean,
        tvAwake: Boolean,
    ): CallAction {
        if (!enabled) { pausedByUs = false; return CallAction.NONE }
        return when (state) {
            CallState.RINGING, CallState.OFFHOOK -> {
                if (pausedByUs || !connected || !tvAwake) CallAction.NONE
                else { pausedByUs = true; CallAction.PAUSE }
            }
            CallState.IDLE -> {
                val resume = pausedByUs && resumeAfterCall && connected && tvAwake
                pausedByUs = false
                if (resume) CallAction.PLAY else CallAction.NONE
            }
        }
    }

    fun reset() { pausedByUs = false }
}
