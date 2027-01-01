package uz.burkozel.online

import uz.burkozel.engine.Game
import uz.burkozel.engine.Move
import uz.burkozel.engine.Round
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.ThreadLocalRandom

/** Connects a session to its friends in every possible way at once, keeps it talking and thinks for the bots. */
class OnlineClient(
    private val session: Session,
    relays: List<Relay> = Relays.PUBLIC,
    /** Also look for friends in the same Wi-Fi; null = only through the relays. */
    near: (() -> List<Way>)? = Lan::ways,
    private val think: (Round) -> Move = { Game.chooseBotMove(it, 2, ThreadLocalRandom.current().nextLong()) },
    private val onLink: (Int) -> Unit = {},
) {
    private val seen: MutableSet<Long> = ConcurrentHashMap.newKeySet()
    private val order = ArrayDeque<Long>()

    @Volatile
    private var closed = false
    private val wake = Object()
    private var woken = false
    private val head: ExecutorService = Executors.newSingleThreadExecutor { r -> Thread(r, "bot").apply { isDaemon = true } }

    private val links: List<Link> = relays.map { RelayLink(it, session.room, session.host, ::receive, ::report) } +
        if (near == null) emptyList() else listOf(if (session.host) LanHost(session.room, ::receive, ::report, near) else LanGuest(session.room, ::receive, ::report, near))

    /** Number of ways that are open now. */
    val online: Int get() = links.count { it.online }

    /** For the problem report: what works and what does not. */
    fun describe(): String = links.joinToString("\n") { it.about }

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
        if (closed) return
        onLink(online)
        session.connected()
        poke()
    }

    private fun poke() = synchronized(wake) {
        woken = true
        wake.notifyAll()
    }

    private fun time() = System.nanoTime() / 1_000_000

    /** The same message comes in several ways, the first copy is enough. */
    private fun receive(b: ByteArray) {
        if (closed || b.size < 12) return
        var id = 0L
        for (i in 0 until 8) id = (id shl 8) or (b[i].toLong() and 255)
        synchronized(order) {
            if (!seen.add(id)) return
            order.addLast(id)
            if (order.size > 400) seen.remove(order.removeAt(0))
        }
        session.receive(b, time())
    }

    private fun run() {
        while (!closed) {
            if (online > 0) session.outgoing(time()).forEach(::send) else session.tick(time())
            session.botTask(time())?.let { t ->
                try {
                    head.execute { session.botMove(t, think(t.round)) }
                } catch (e: RejectedExecutionException) {
                    // closed meanwhile
                }
            }
            synchronized(wake) {
                if (!woken && !closed) wake.wait(250)
                woken = false
            }
        }
    }

    private fun send(m: ByteArray): Boolean = links.count { it.publish(m) } > 0

    /** Says goodbye and disconnects. */
    fun leave() = finish(session.leave())

    /** Disconnects without a word: the game can be continued later. */
    fun close() = finish(emptyList())

    private fun finish(bye: List<ByteArray>) {
        if (closed) return
        closed = true
        head.shutdownNow()
        poke()
        Thread {
            // the farewell must arrive even if the connection has just been lost
            var said = 0
            val end = time() + 9000
            while (bye.isNotEmpty() && said < 4 && time() < end) {
                if (bye.count(::send) > 0) said++
                Thread.sleep(350)
            }
            links.forEach { it.close() }
        }.apply { isDaemon = true }.start()
    }
}
