package uz.burkozel.online

import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.EOFException
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.Socket
import java.net.SocketTimeoutException
import java.security.SecureRandom
import java.util.Base64
import java.util.concurrent.atomic.AtomicBoolean
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory

/** One way to reach a relay server. */
data class Endpoint(val host: String, val port: Int, val tls: Boolean = true, val webSocket: Boolean = false) {
    override fun toString() = (if (webSocket) "ws" else "mqtt") + (if (tls) "s" else "") + "://$host:$port"
}

/** One relay server; its endpoints are tried in turn. */
class Relay(val name: String, val endpoints: List<Endpoint>)

/** Free public relays. The messages are encrypted, so a relay sees only noise; the game goes on while any one of them works. */
object Relays {
    val PUBLIC: List<Relay> = listOf(
        Relay("emqx", listOf(Endpoint("broker.emqx.io", 8883), Endpoint("broker.emqx.io", 8084, webSocket = true))),
        Relay("hivemq", listOf(Endpoint("broker.hivemq.com", 8883), Endpoint("broker.hivemq.com", 8884, webSocket = true))),
        Relay("emqx-cn", listOf(Endpoint("broker-cn.emqx.io", 8883), Endpoint("broker-cn.emqx.io", 8084, webSocket = true))),
        Relay("eclipse", listOf(Endpoint("mqtt.eclipseprojects.io", 443, webSocket = true), Endpoint("mqtt.eclipseprojects.io", 8883))),
        Relay("mosquitto", listOf(Endpoint("test.mosquitto.org", 8886), Endpoint("test.mosquitto.org", 8081, webSocket = true))),
    )
}

/**
 * A very small MQTT 3.1.1 client: one subscription, messages of quality 0. Keeps connecting until it is closed.
 * Lost messages are the business of the session, which repeats everything that has not been confirmed.
 */
class MqttLink(
    private val relay: Relay,
    private val listenTopic: String,
    private val onMessage: (ByteArray) -> Unit,
    private val onState: () -> Unit,
    private val keepAliveSeconds: Int = 24,
) {
    @Volatile
    private var closed = false

    @Volatile
    private var socket: Socket? = null

    @Volatile
    private var out: OutputStream? = null

    /** Endpoint in use, null while there is no connection. */
    @Volatile
    var online: Endpoint? = null
        private set

    /** Why the last attempt failed, for the problem report. */
    @Volatile
    var lastError: String = ""
        private set

    private val wake = Object()
    private var nudged = false
    private val started = AtomicBoolean()
    private val thread = Thread({ run() }, "relay-${relay.name}").apply { isDaemon = true }

    fun start() {
        if (started.compareAndSet(false, true)) thread.start()
    }

    /** The network has changed or the application is back on the screen: do not wait for the next attempt. */
    fun nudge() {
        synchronized(wake) {
            nudged = true
            wake.notifyAll()
        }
    }

    /** The phone has moved to another network: the old connection is dead even if nobody has said so. */
    fun reconnect() {
        val s = socket
        Thread { quietly(s) }.apply { isDaemon = true }.start()
        nudge()
    }

    fun close() {
        closed = true
        nudge()
        val s = socket
        val o = out
        // closing may touch the network, which is not allowed on the main thread of Android
        Thread {
            try {
                if (o != null) synchronized(o) { o.write(byteArrayOf(0xE0.toByte(), 0)); o.flush() }
            } catch (e: IOException) {
                // the other side will notice by itself
            }
            quietly(s)
        }.apply { isDaemon = true }.start()
    }

    /** False when the message could not even be written. Must not be called from the main thread. */
    fun publish(topic: String, payload: ByteArray): Boolean {
        val o = out ?: return false
        val body = ByteArrayOutputStream()
        body.text(topic)
        body.write(payload)
        return try {
            send(o, 0x30, body.toByteArray())
            true
        } catch (e: IOException) {
            quietly(socket)
            false
        }
    }

    private fun run() {
        var attempt = 0
        while (!closed) {
            val e = relay.endpoints[attempt % relay.endpoints.size]
            var good = false
            try {
                session(e) { good = true }
            } catch (x: IOException) {
                lastError = "$e: ${x.javaClass.simpleName} ${x.message ?: ""}"
            } catch (x: RuntimeException) {
                // whatever a strange server or network does, the next attempt must follow
                lastError = "$e: $x"
            } finally {
                quietly(socket)
                socket = null
                out = null
                if (online != null) {
                    online = null
                    onState()
                }
            }
            if (closed) break
            attempt = if (good) 0 else attempt + 1
            // a second endpoint is tried at once, after that the pauses grow; a dead server is asked once a minute
            val round = attempt / relay.endpoints.size
            val pause = if (good) 700L else if (attempt % relay.endpoints.size != 0) 150L else minOf(60_000L, 1000L shl minOf(round, 6))
            synchronized(wake) {
                if (!nudged) wake.wait(pause)
                nudged = false
            }
        }
    }

    private fun session(e: Endpoint, ready: () -> Unit) {
        val plain = Socket()
        socket = plain
        plain.tcpNoDelay = true
        plain.connect(InetSocketAddress(e.host, e.port), CONNECT_MS)
        plain.soTimeout = CONNECT_MS
        var s: Socket = plain
        if (e.tls) {
            val t = (SSLSocketFactory.getDefault() as SSLSocketFactory).createSocket(plain, e.host, e.port, true) as SSLSocket
            t.sslParameters = t.sslParameters.apply { endpointIdentificationAlgorithm = "HTTPS" }
            t.startHandshake()
            s = t
            socket = t
        }
        var input: InputStream = s.getInputStream().buffered()
        var output: OutputStream = BufferedOutputStream(s.getOutputStream())
        if (e.webSocket) {
            WebSocket.handshake(input, output, e)
            output = WebSocket.Out(output)
            input = WebSocket.In(input, output)
        }
        connect(input, output)
        out = output
        online = e
        ready()
        onState()
        // silence for half of the keep-alive time: say hello; silence after that too: the connection is dead
        s.soTimeout = keepAliveSeconds * 500
        var silent = false
        while (!closed) {
            val head = try {
                input.read()
            } catch (x: SocketTimeoutException) {
                if (silent) throw IOException("no answer")
                silent = true
                send(output, 0xC0, ByteArray(0))
                continue
            }
            if (head < 0) throw EOFException("closed by server")
            silent = false
            val body = rest(input)
            if (head shr 4 == 3 && body.size >= 2) {
                val topic = ((body[0].toInt() and 255) shl 8) or (body[1].toInt() and 255)
                val from = 2 + topic + if ((head shr 1) and 3 > 0) 2 else 0
                if (from <= body.size) onMessage(body.copyOfRange(from, body.size))
            }
        }
    }

    private fun connect(input: InputStream, output: OutputStream) {
        val b = ByteArrayOutputStream()
        b.text("MQTT")
        b.write(4)
        b.write(2) // clean session
        b.write(keepAliveSeconds shr 8)
        b.write(keepAliveSeconds and 255)
        b.text("bkz" + ByteArray(8).also { RANDOM.nextBytes(it) }.joinToString("") { "%02x".format(it) })
        send(output, 0x10, b.toByteArray())
        if (input.read() != 0x20) throw IOException("no CONNACK")
        val ack = rest(input)
        if (ack.size < 2 || ack[1].toInt() != 0) throw IOException("refused ${ack.lastOrNull()}")
        val sub = ByteArrayOutputStream()
        sub.write(0)
        sub.write(1)
        sub.text(listenTopic)
        sub.write(0)
        send(output, 0x82, sub.toByteArray())
        if (input.read() != 0x90) throw IOException("no SUBACK")
        if ((rest(input).lastOrNull()?.toInt() ?: 0x80) and 0x80 != 0) throw IOException("subscription refused")
    }

    private fun send(o: OutputStream, head: Int, body: ByteArray) {
        val p = ByteArrayOutputStream(body.size + 5)
        p.write(head)
        var n = body.size
        do {
            var d = n and 127
            n = n shr 7
            if (n > 0) d = d or 128
            p.write(d)
        } while (n > 0)
        p.write(body)
        synchronized(o) {
            o.write(p.toByteArray())
            o.flush()
        }
    }

    private fun rest(input: InputStream): ByteArray {
        var len = 0
        var shift = 0
        while (true) {
            val d = input.read()
            if (d < 0 || shift > 21) throw EOFException("bad length")
            len = len or ((d and 127) shl shift)
            if (d and 128 == 0) break
            shift += 7
        }
        if (len > MAX_PACKET) throw IOException("packet of $len bytes")
        return input.exactly(len)
    }

    private fun ByteArrayOutputStream.text(s: String) {
        val b = s.toByteArray(Charsets.UTF_8)
        write(b.size shr 8)
        write(b.size and 255)
        write(b)
    }

    companion object {
        private const val CONNECT_MS = 9000
        private const val MAX_PACKET = 64 * 1024
        internal val RANDOM = SecureRandom()

        private fun quietly(s: Socket?) {
            try {
                s?.close()
            } catch (e: IOException) {
                // it is closed anyway
            }
        }

        internal fun InputStream.exactly(n: Int): ByteArray {
            val b = ByteArray(n)
            var at = 0
            while (at < n) {
                val r = read(b, at, n - at)
                if (r < 0) throw EOFException("closed in the middle")
                at += r
            }
            return b
        }
    }
}

/** Client side of a WebSocket, only what MQTT needs: binary messages in both directions. */
internal object WebSocket {
    fun handshake(input: InputStream, output: OutputStream, e: Endpoint) {
        val key = Base64.getEncoder().encodeToString(ByteArray(16).also { MqttLink.RANDOM.nextBytes(it) })
        output.write(
            ("GET /mqtt HTTP/1.1\r\nHost: ${e.host}:${e.port}\r\nUpgrade: websocket\r\nConnection: Upgrade\r\n" +
                "Sec-WebSocket-Key: $key\r\nSec-WebSocket-Version: 13\r\nSec-WebSocket-Protocol: mqtt\r\n\r\n").toByteArray()
        )
        output.flush()
        val head = StringBuilder()
        while (!head.endsWith("\r\n\r\n")) {
            val c = input.read()
            if (c < 0 || head.length > 8000) throw IOException("no WebSocket answer")
            head.append(c.toChar())
        }
        if (!head.startsWith("HTTP/1.1 101")) throw IOException(head.lineSequence().first())
    }

    class Out(private val o: OutputStream) : OutputStream() {
        override fun write(b: Int) = write(byteArrayOf(b.toByte()), 0, 1)

        override fun write(b: ByteArray, off: Int, len: Int) = frame(2, b, off, len)

        override fun flush() = o.flush()

        fun frame(op: Int, b: ByteArray, off: Int, len: Int) {
            val mask = ByteArray(4).also { MqttLink.RANDOM.nextBytes(it) }
            val f = ByteArrayOutputStream(len + 14)
            f.write(0x80 or op)
            if (len < 126) f.write(0x80 or len) else {
                f.write(0x80 or 126)
                f.write(len shr 8)
                f.write(len and 255)
            }
            f.write(mask)
            for (i in 0 until len) f.write(b[off + i].toInt() xor mask[i and 3].toInt())
            synchronized(o) { o.write(f.toByteArray()) }
        }
    }

    class In(private val i: InputStream, private val out: Out) : InputStream() {
        private var data = ByteArray(0)
        private var at = 0

        private fun fill(): Boolean {
            while (at >= data.size) {
                val h = i.read()
                if (h < 0) return false
                val l = i.read()
                if (l < 0) return false
                fun number(bytes: Int) = with(MqttLink) { i.exactly(bytes) }.fold(0L) { a, b -> (a shl 8) or (b.toLong() and 255) }
                val len = when (val short = l and 127) {
                    126 -> number(2)
                    127 -> number(8)
                    else -> short.toLong()
                }
                if (len !in 0..128 * 1024) throw IOException("frame of $len bytes")
                val mask = if (l and 128 != 0) with(MqttLink) { i.exactly(4) } else null
                val b = with(MqttLink) { i.exactly(len.toInt()) }
                if (mask != null) for (k in b.indices) b[k] = (b[k].toInt() xor mask[k and 3].toInt()).toByte()
                when (h and 15) {
                    8 -> return false
                    9 -> {
                        out.frame(10, b, 0, b.size)
                        out.flush()
                    }
                    0, 1, 2 -> {
                        data = b
                        at = 0
                    }
                }
            }
            return true
        }

        override fun read(): Int = if (fill()) data[at++].toInt() and 255 else -1

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            if (len == 0) return 0
            if (!fill()) return -1
            val n = minOf(len, data.size - at)
            data.copyInto(b, off, at, at + n)
            at += n
            return n
        }
    }
}
