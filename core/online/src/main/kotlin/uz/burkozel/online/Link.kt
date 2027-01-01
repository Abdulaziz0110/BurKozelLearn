package uz.burkozel.online

import java.io.BufferedInputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketAddress
import java.net.SocketException
import java.net.SocketTimeoutException
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.LinkedBlockingQueue

/** One way to the friends. Several work side by side, the first copy of a message wins. */
interface Link {
    /** Somebody can hear me through it. */
    val online: Boolean

    /** For the problem report. */
    val about: String

    fun start()
    fun publish(payload: ByteArray): Boolean
    /** Tries again at once. */
    fun nudge()
    /** The network of the phone is another one now. */
    fun reconnect()
    fun close()
}

/**
 * One network of the phone in which friends may be near. A phone with mobile internet sends everything there by itself,
 * so a socket for the Wi-Fi next to it has to be tied to that network.
 */
class Way(val places: () -> List<InetAddress>, val udp: (DatagramSocket) -> Unit = {}, val tcp: (Socket) -> Unit = {})

/** The way through a public relay on the internet. */
internal class RelayLink(relay: Relay, room: Room, host: Boolean, onMessage: (ByteArray) -> Unit, onChange: () -> Unit) : Link {
    private val target = room.topic(!host)
    private val link = MqttLink(relay, room.topic(host), onMessage, { onChange() })

    override val online get() = link.online != null
    override val about get() = link.online?.let { "$it ulangan" } ?: link.lastError.ifEmpty { "ulanmoqda" }
    override fun start() = link.start()
    override fun publish(payload: ByteArray) = link.publish(target, payload)
    override fun nudge() = link.nudge()
    override fun reconnect() = link.reconnect()
    override fun close() = link.close()
}

/**
 * Friends in one Wi-Fi, or around one phone that shares its network, find each other without internet:
 * the guest asks aloud for the room, the host answers with the door to knock on. What goes through the door is sealed as everywhere.
 */
object Lan {
    /** Where the question is heard; the next one is taken when another application holds the first. */
    internal val PORTS = intArrayOf(47825, 47826, 47827)
    internal const val MAX = 64 * 1024
    private val ASK = "burkozel?".toByteArray()
    private val TELL = "burkozel!".toByteArray()

    internal fun ask(room: Room): ByteArray = ASK + room.place.toByteArray()
    internal fun tell(room: Room, port: Int): ByteArray = TELL + room.place.toByteArray() + byteArrayOf((port shr 8).toByte(), port.toByte())

    internal fun isAsk(p: DatagramPacket, room: Room) = body(p).contentEquals(ask(room))

    /** Port in an answer about this room, else 0. */
    internal fun port(p: DatagramPacket, room: Room): Int {
        val b = body(p)
        val head = TELL + room.place.toByteArray()
        if (b.size != head.size + 2 || !b.copyOf(head.size).contentEquals(head)) return 0
        return (b[head.size].toInt() and 255 shl 8) or (b[head.size + 1].toInt() and 255)
    }

    private fun body(p: DatagramPacket) = p.data.copyOfRange(p.offset, p.offset + p.length)

    /** Without knowledge about the networks the system decides itself. */
    fun ways(): List<Way> = listOf(Way(::everywhere))

    /** Everybody in the networks of this phone; the first address of a network is the phone that shares it. */
    fun everywhere(): List<InetAddress> {
        val out = LinkedHashSet<InetAddress>()
        try {
            for (i in NetworkInterface.getNetworkInterfaces()) {
                if (!i.isUp || i.isLoopback) continue
                for (a in i.interfaceAddresses) {
                    val own = a.address as? Inet4Address ?: continue
                    a.broadcast?.let { out.add(it) }
                    if (own.isSiteLocalAddress) out.add(InetAddress.getByAddress(own.address.also { it[3] = 1 }))
                }
            }
            out.add(InetAddress.getByAddress(byteArrayOf(-1, -1, -1, -1)))
        } catch (e: SocketException) {
            // no network at all
        } catch (e: NullPointerException) {
            // some phones return nothing at all instead of an empty list
        }
        return out.toList()
    }

    /** Is this phone in some local network, its own one included? */
    fun near(): Boolean = try {
        NetworkInterface.getNetworkInterfaces()?.asSequence()?.any { i ->
            i.isUp && !i.isLoopback && !i.isPointToPoint && i.interfaceAddresses.any { a -> a.broadcast != null && (a.address as? Inet4Address)?.isSiteLocalAddress == true }
        } == true
    } catch (e: SocketException) {
        false
    }

    internal fun quietly(c: AutoCloseable?) {
        try {
            c?.close()
        } catch (e: IOException) {
            // closed already
        }
    }
}

/** One friend at the other end of a cable: reads in the calling thread, writes in its own, so a dead line holds up nobody. */
private class Pipe(private val socket: Socket, private val name: String) {
    private val box = LinkedBlockingQueue<ByteArray>(40)

    @Volatile
    private var closed = false

    fun start() = Thread({
        try {
            val out = DataOutputStream(socket.getOutputStream().buffered())
            while (!closed) {
                val b = box.take()
                if (closed) break
                out.writeInt(b.size)
                out.write(b)
                if (box.isEmpty()) out.flush()
            }
        } catch (e: IOException) {
            close()
        } catch (e: InterruptedException) {
            close()
        }
    }, name).apply { isDaemon = true }.start()

    fun send(b: ByteArray): Boolean {
        if (closed) return false
        if (!box.offer(b)) close()
        return !closed
    }

    /** Hands over everything that comes until the line breaks or nothing is heard for too long. */
    fun listen(f: (ByteArray) -> Unit) {
        socket.soTimeout = SILENT
        val i = DataInputStream(BufferedInputStream(socket.getInputStream()))
        while (!closed) {
            val n = i.readInt()
            if (n !in 1..Lan.MAX) throw IOException("size $n")
            f(ByteArray(n).also { i.readFully(it) })
        }
    }

    fun close() {
        closed = true
        box.clear()
        box.offer(ByteArray(0))
        Lan.quietly(socket)
    }

    private companion object {
        /** Both sides speak at least every four seconds. */
        const val SILENT = 14_000
    }
}

/** The host waits for friends in the same network. */
internal class LanHost(
    private val room: Room, private val onMessage: (ByteArray) -> Unit, private val onChange: () -> Unit,
    private val ways: () -> List<Way> = Lan::ways, private val ports: IntArray = Lan.PORTS,
) : Link {
    private val pipes = CopyOnWriteArrayList<Pipe>()

    @Volatile
    private var closed = false

    @Volatile
    private var door: ServerSocket? = null

    @Volatile
    private var ear: DatagramSocket? = null

    override val online get() = pipes.isNotEmpty()
    override val about get() = "Wi-Fi: ${pipes.size} ta do'st, eshik ${door?.localPort ?: "yopiq"}, quloq ${ear?.localPort ?: "yopiq"}"

    override fun start() {
        thread("lan-door") {
            val d = ServerSocket(0, 8)
            door = d
            if (closed) Lan.quietly(d)
            while (!closed) d.accept().let { s -> if (pipes.size >= 8) Lan.quietly(s) else thread("lan-friend") { serve(s) } }
        }
        thread("lan-ear") { hear() }
    }

    private fun serve(s: Socket) {
        s.tcpNoDelay = true
        val p = Pipe(s, "lan-out")
        pipes.add(p)
        p.start()
        onChange()
        try {
            p.listen(onMessage)
        } finally {
            p.close()
            pipes.remove(p)
            onChange()
        }
    }

    private fun hear() {
        val buf = ByteArray(200)
        while (!closed) {
            val s = open() ?: return
            ear = s
            try {
                while (!closed) {
                    val p = DatagramPacket(buf, buf.size)
                    s.receive(p)
                    val port = door?.localPort ?: continue
                    if (Lan.isAsk(p, room)) answer(Lan.tell(room, port), p.socketAddress)
                }
            } catch (e: IOException) {
                // another network: listen again
                if (!closed) Thread.sleep(1000)
            } finally {
                s.close()
            }
        }
    }

    /** Through every network: only one of them leads back to the friend. */
    private fun answer(text: ByteArray, to: SocketAddress) {
        for (w in ways()) try {
            DatagramSocket().use {
                w.udp(it)
                it.send(DatagramPacket(text, text.size, to))
            }
        } catch (e: IOException) {
            // not this one
        }
    }

    private fun open(): DatagramSocket? {
        while (!closed) {
            for (p in ports) try {
                return DatagramSocket(null).apply {
                    broadcast = true
                    bind(InetSocketAddress(p))
                }
            } catch (e: SocketException) {
                // taken: the next one
            }
            Thread.sleep(3000)
        }
        return null
    }

    private fun thread(name: String, f: () -> Unit) = Thread({
        try {
            f()
        } catch (e: IOException) {
            // closed
        } catch (e: InterruptedException) {
            // closed
        }
    }, name).apply { isDaemon = true }.start()

    override fun publish(payload: ByteArray): Boolean = pipes.count { it.send(payload) } > 0

    override fun nudge() = Unit

    override fun reconnect() {
        ear?.close()
    }

    override fun close() {
        closed = true
        Lan.quietly(door)
        ear?.close()
        pipes.forEach { it.close() }
    }
}

/** The guest looks for the host in the same network. */
internal class LanGuest(
    private val room: Room, private val onMessage: (ByteArray) -> Unit, private val onChange: () -> Unit,
    private val ways: () -> List<Way> = Lan::ways, private val ports: IntArray = Lan.PORTS,
) : Link {
    private class Door(val at: InetSocketAddress, val way: Way)

    @Volatile
    private var closed = false

    @Volatile
    private var pipe: Pipe? = null
    private val wake = Object()
    private var woken = false
    private var misses = 0

    override val online get() = pipe != null
    override val about get() = if (online) "Wi-Fi: mezbon topildi" else "Wi-Fi: qidirilmoqda"

    override fun start() = Thread({
        while (!closed) {
            try {
                val d = find()
                if (d != null) {
                    misses = 0
                    talk(d)
                } else misses++
            } catch (e: IOException) {
                misses++
            } catch (e: InterruptedException) {
                break
            }
            synchronized(wake) {
                // the first half a minute often, then rarely: the friend may be in another town
                if (!woken && !closed) wake.wait(if (misses < 20) 300L else if (misses < 60) 4000L else 20_000L)
                woken = false
            }
        }
    }, "lan-guest").apply { isDaemon = true }.start()

    private fun find(): Door? {
        val q = Lan.ask(room)
        val ears = ArrayList<kotlin.Pair<DatagramSocket, Way>>()
        try {
            for (w in ways()) {
                val s = DatagramSocket()
                ears.add(s to w)
                try {
                    w.udp(s)
                    s.broadcast = true
                    s.soTimeout = 60
                } catch (e: IOException) {
                    // the network has just gone
                    continue
                }
                for (a in w.places()) for (p in ports) try {
                    s.send(DatagramPacket(q, q.size, a, p))
                } catch (e: IOException) {
                    // this way is closed
                }
            }
            val buf = ByteArray(200)
            val end = System.nanoTime() + 1_200_000_000L
            while (!closed && System.nanoTime() < end) for ((s, w) in ears) {
                val p = DatagramPacket(buf, buf.size)
                try {
                    s.receive(p)
                } catch (e: SocketTimeoutException) {
                    continue
                }
                val port = Lan.port(p, room)
                if (port != 0) return Door(InetSocketAddress(p.address, port), w)
            }
        } finally {
            ears.forEach { it.first.close() }
        }
        return null
    }

    private fun talk(d: Door) {
        val s = Socket()
        try {
            d.way.tcp(s)
            s.connect(d.at, 3000)
            s.tcpNoDelay = true
        } catch (e: IOException) {
            Lan.quietly(s)
            throw e
        }
        val p = Pipe(s, "lan-out")
        pipe = p
        if (closed) p.close()
        p.start()
        onChange()
        try {
            p.listen(onMessage)
        } finally {
            p.close()
            pipe = null
            onChange()
        }
    }

    override fun publish(payload: ByteArray) = pipe?.send(payload) == true

    override fun nudge() = synchronized(wake) {
        woken = true
        misses = 0
        wake.notifyAll()
    }

    override fun reconnect() {
        pipe?.close()
        nudge()
    }

    override fun close() {
        closed = true
        pipe?.close()
        nudge()
    }
}
