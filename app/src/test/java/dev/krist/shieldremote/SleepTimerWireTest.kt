package dev.krist.shieldremote

import dev.krist.shieldremote.net.PairingClient
import dev.krist.shieldremote.net.RemoteSession
import dev.krist.shieldremote.net.TlsConnector
import dev.krist.shieldremote.net.clientSslContext
import dev.krist.shieldremote.proto.Remote
import dev.krist.shieldremote.protocol.SelfSignedCert
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

/** Wire check: the sleep-timer keys MEDIA_PAUSE (127) then SLEEP (223) reach the mock TV. Runs only when MOCKTV_DIR is set. */
class SleepTimerWireTest {
    private val dir = System.getenv("MOCKTV_DIR")

    @Test fun pauseThenSleepOnWire() {
        assumeTrue(dir != null)
        // Other mock tests share the log: only look at what this test adds.
        val before = File(dir, "mocktv.log").let { if (it.exists()) it.readText().length else 0 }
        val kp = SelfSignedCert.generateKeyPair()
        val cert = SelfSignedCert.create(kp, "wire")
        val ctx = clientSslContext(kp.private, cert)
        PairingClient({ ctx }, { cert }, "127.0.0.1", 6467).apply { start("wire", null); Thread.sleep(200); finish(File(dir, "code.txt").readText().trim()); close() }
        val ready = CountDownLatch(1)
        val s = RemoteSession(TlsConnector.connect(ctx, "127.0.0.1", 6466, null), Remote.Feature.DEFAULT, object : RemoteSession.Listener {
            override fun onReady() = ready.countDown()
            override fun onMessage(msg: Remote.Msg) {}
            override fun onDeviceInfo(info: Remote.DeviceInfo) {}
        })
        thread { s.run() }
        assertTrue(ready.await(5, TimeUnit.SECONDS))
        s.send(Remote.keyInject(Remote.Key.MEDIA_PAUSE))
        Thread.sleep(600)
        s.send(Remote.keyInject(Remote.Key.SLEEP))
        Thread.sleep(800)
        val l = File(dir, "mocktv.log").readText().drop(before)
        val pause = l.indexOf("KEYCODE_MEDIA_PAUSE")
        val sleep = l.indexOf("KEYCODE_SLEEP")
        println("wire: pause idx=$pause sleep idx=$sleep")
        l.lines().filter { it.contains("key_inject") }.forEach { println(it) }
        assertTrue("MEDIA_PAUSE logged", pause >= 0)
        assertTrue("SLEEP logged after pause", sleep > pause)
        s.close()
    }
}
