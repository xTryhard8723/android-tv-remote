package dev.krist.shieldremote

import dev.krist.shieldremote.net.PairingClient
import dev.krist.shieldremote.net.RemoteSession
import dev.krist.shieldremote.net.TlsConnector
import dev.krist.shieldremote.net.clientSslContext
import dev.krist.shieldremote.proto.Remote
import dev.krist.shieldremote.protocol.SelfSignedCert
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

/**
 * Wire check for the reported sequence: volume down, then the app disconnects (leaving the app),
 * then reconnect and press volume again. Every volume key on the wire must be SHORT (never
 * START_LONG), and later volume presses must still arrive. Runs only when MOCKTV_DIR is set.
 */
class VolumeExitWireTest {
    private val dir = System.getenv("MOCKTV_DIR")

    private fun connect(ctx: javax.net.ssl.SSLContext): RemoteSession {
        val ready = CountDownLatch(1)
        val s = RemoteSession(TlsConnector.connect(ctx, "127.0.0.1", 6466, null), Remote.Feature.DEFAULT, object : RemoteSession.Listener {
            override fun onReady() = ready.countDown()
            override fun onMessage(msg: Remote.Msg) {}
            override fun onDeviceInfo(info: Remote.DeviceInfo) {}
        })
        thread { s.run() }
        assertTrue(ready.await(5, TimeUnit.SECONDS))
        return s
    }

    @Test fun volumeDownThenDisconnectThenVolumeAgain() {
        assumeTrue(dir != null)
        val logFile = File(dir, "mocktv.log")
        val before = if (logFile.exists()) logFile.readText().length else 0
        val kp = SelfSignedCert.generateKeyPair()
        val cert = SelfSignedCert.create(kp, "volume-exit")
        val ctx = clientSslContext(kp.private, cert)
        PairingClient({ ctx }, { cert }, "127.0.0.1", 6467).apply { start("volume-exit", null); Thread.sleep(200); finish(File(dir, "code.txt").readText().trim()); close() }

        val s1 = connect(ctx)
        s1.send(Remote.keyInject(Remote.Key.VOLUME_DOWN))
        Thread.sleep(500)
        s1.close() // the link going away after leaving the app
        Thread.sleep(500)

        val s2 = connect(ctx)
        s2.send(Remote.keyInject(Remote.Key.VOLUME_DOWN))
        Thread.sleep(300)
        s2.send(Remote.keyInject(Remote.Key.VOLUME_UP))
        Thread.sleep(800)
        s2.close()

        val keys = logFile.readText().drop(before).lines().filter { it.contains("remote_key_inject") }
        keys.forEach { println(it) }
        val vol = keys.filter { it.contains("KEYCODE_VOLUME_DOWN") || it.contains("KEYCODE_VOLUME_UP") }
        assertEquals("volume down, then down + up after reconnect", 3, vol.size)
        assertTrue(vol[0].contains("KEYCODE_VOLUME_DOWN"))
        assertTrue(vol[2].contains("KEYCODE_VOLUME_UP"))
        assertTrue("all volume keys are SHORT: $vol", vol.all { it.contains("direction: SHORT") })
        assertFalse("no held volume key", vol.any { it.contains("START_LONG") })
    }
}
