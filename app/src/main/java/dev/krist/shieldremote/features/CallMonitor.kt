package dev.krist.shieldremote.features

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.telephony.PhoneStateListener
import android.telephony.TelephonyCallback
import android.telephony.TelephonyManager
import androidx.core.content.ContextCompat

/** Watches phone call state from the foreground service (works while the app is backgrounded). */
class CallMonitor(private val context: Context, private val onState: (CallState) -> Unit) {
    private var registered = false
    private var callback: Any? = null
    @Suppress("DEPRECATION")
    private var listener: PhoneStateListener? = null

    val running: Boolean get() = registered

    private fun map(s: Int) = when (s) {
        TelephonyManager.CALL_STATE_RINGING -> CallState.RINGING
        TelephonyManager.CALL_STATE_OFFHOOK -> CallState.OFFHOOK
        else -> CallState.IDLE
    }

    fun hasPermission() = ContextCompat.checkSelfPermission(context, Manifest.permission.READ_PHONE_STATE) == PackageManager.PERMISSION_GRANTED

    @SuppressLint("MissingPermission")
    @Suppress("DEPRECATION")
    fun start() {
        if (registered || !hasPermission()) return
        val tm = context.getSystemService(TelephonyManager::class.java) ?: return
        runCatching {
            if (Build.VERSION.SDK_INT >= 31) {
                val cb = object : TelephonyCallback(), TelephonyCallback.CallStateListener {
                    override fun onCallStateChanged(state: Int) = onState(map(state))
                }
                callback = cb
                tm.registerTelephonyCallback(context.mainExecutor, cb)
            } else {
                val l = object : PhoneStateListener() {
                    @Deprecated("Deprecated in Java")
                    override fun onCallStateChanged(state: Int, phoneNumber: String?) = onState(map(state))
                }
                listener = l
                tm.listen(l, PhoneStateListener.LISTEN_CALL_STATE)
            }
            registered = true
        }
    }

    @Suppress("DEPRECATION")
    fun stop() {
        if (!registered) return
        val tm = context.getSystemService(TelephonyManager::class.java)
        runCatching {
            if (Build.VERSION.SDK_INT >= 31) (callback as? TelephonyCallback)?.let { tm?.unregisterTelephonyCallback(it) }
            else listener?.let { tm?.listen(it, PhoneStateListener.LISTEN_NONE) }
        }
        callback = null; listener = null; registered = false
    }
}
