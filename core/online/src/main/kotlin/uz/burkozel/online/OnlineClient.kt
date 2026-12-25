package uz.burkozel.online

import java.util.concurrent.ConcurrentHashMap

/** Connects a session to several relays at once and keeps it talking. */
class OnlineClient(private val session: Session, relays: List<Relay> = Relays.PUBLIC, private val onLink: (Int) -> Unit = {}) {
    private val seen: MutableSet<Long> = ConcurrentHashMap.newKeySet()
    private val order = ArrayDeque<Long>()

    @Volatile
    private var closed = false
    private val wake = Object()
    private var woken = false

    private val links: List<MqttLink> = relays.map { MqttLink(it, session.room.topic(session.host), ::receive, { report() }) }
    private val target = session.room.topic(!session.host)

    /** Number of relays that are connected now. */
    val online: Int get() = links.count { it.online != null }

    /** For the problem report: what works and what does not. */
    fun describe(): String = links.joinToString("\n") { it.online?.let { e -> "$e ulangan" } ?: it.lastError.ifEmpty { "ulanmoqda" } }

    private val thread = Thread({ run() }, "online").apply { isDaemon = true }

    fun start() {
        session.onDirty = ::poke
        links.forEach { it.start() }
        thread.start()
    }

    fun nudge() {
        links.forEach { it.nudge() }
        poke()
    }

    /** Another network: connect again at once. */
    fun reconnect() = links.forEach { it.reconnect() }

    private fun report() {
        onLink(online)
        session.connected()
        poke()
    }

    private fun poke() = synchronized(wake) {
        woken = true
        wake.notifyAll()
    }

    private fun time() = System.nanoTime() / 1_000_000

    /** The same message comes through every relay, the first copy is enough. */
    private fun receive(b: ByteArray) {
        if (closed || b.size < 12) return
        var id = 0L
        for (i in 0 until 8) id = (id shl 8) or (b[i].toLong() and 255)
        synchronized(order) {
            if (!seen.add(id)) return
            order.addLast(id)
            if (order.size > 300) seen.remove(order.removeFirst())
        }
        session.receive(b, time())
    }

    private fun run() {
        while (!closed) {
            if (online > 0) session.outgoing(time())?.let { m -> send(m) } else session.tick(time())
            synchronized(wake) {
                if (!woken && !closed) wake.wait(250)
                woken = false
            }
        }
    }

    private fun send(m: ByteArray): Boolean = links.count { it.publish(target, m) } > 0

    /** Says goodbye and disconnects. */
    fun leave() {
        val bye = session.leave()
        finish(bye)
    }

    /** Disconnects without a word: the game can be continued later. */
    fun close() = finish(null)

    private fun finish(bye: ByteArray?) {
        if (closed) return
        closed = true
        poke()
        Thread {
            // the farewell must arrive even if the connection has just been lost
            var said = 0
            val end = time() + 9000
            while (bye != null && said < 4 && time() < end) {
                if (send(bye)) said++
                Thread.sleep(350)
            }
            links.forEach { it.close() }
        }.apply { isDaemon = true }.start()
    }
}
