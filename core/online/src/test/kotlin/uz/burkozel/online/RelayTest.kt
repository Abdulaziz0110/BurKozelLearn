package uz.burkozel.online

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import uz.burkozel.engine.Cards
import uz.burkozel.engine.Move
import uz.burkozel.engine.TableView
import java.io.File
import java.net.ServerSocket
import java.util.concurrent.TimeUnit

/** Two real clients through a real MQTT server (mosquitto on this computer, or the public ones with -Plive). */
class RelayTest {
    private class Broker {
        val tcp = ServerSocket(0).use { it.localPort }
        val ws = ServerSocket(0).use { it.localPort }
        private val conf = File.createTempFile("mosquitto", ".conf").apply {
            writeText("allow_anonymous true\nlistener $tcp 127.0.0.1\nlistener $ws 127.0.0.1\nprotocol websockets\n")
            deleteOnExit()
        }
        private var p: Process? = null

        fun start() {
            p = ProcessBuilder("mosquitto", "-c", conf.path).redirectErrorStream(true).redirectOutput(File("/dev/null")).start()
        }

        fun stop() {
            p?.destroyForcibly()?.waitFor(5, TimeUnit.SECONDS)
        }
    }

    private fun hasMosquitto() = System.getenv("PATH").split(':').plus("/usr/sbin").any { File(it, "mosquitto").canExecute() }

    private fun move(v: TableView): Move {
        if (v.canBura()) return Move(Move.BURA, 0)
        val h = Cards.list(v.hand)
        if (!v.trickActive) return Move(Move.LEAD, Cards.bit(h[0]))
        for (sub in 1 until (1 shl h.size)) {
            var m = 0L
            for (i in h.indices) if (sub and (1 shl i) != 0) m = m or Cards.bit(h[i])
            if (v.canAnswer(m, true)) return Move(Move.UP, m)
        }
        return Move(Move.DOWN, h.take(v.k).fold(0L) { a, c -> a or Cards.bit(c) })
    }

    private fun waitFor(what: String, ms: Long = 30_000, info: () -> String = { "" }, f: () -> Boolean) {
        val end = System.currentTimeMillis() + ms
        while (!f()) {
            assertTrue("$what: vaqt tugadi. ${info()}", System.currentTimeMillis() < end)
            Thread.sleep(10)
        }
    }

    /** Plays one round; returns the average time from a move to its appearance at the other side. */
    private fun round(a: Session, b: Session, info: () -> String, middle: () -> Unit = {}): Double {
        waitFor("boshlanish", 40_000, info) { a.state.stage == Stage.PLAYING && b.state.stage == Stage.PLAYING }
        var n = 0
        var total = 0L
        while (a.state.stage == Stage.PLAYING) {
            val s = if (a.state.view?.myTurn == true) a else b
            waitFor("navbat", 40_000, info) { s.state.view?.myTurn == true && !s.state.sending || a.state.stage != Stage.PLAYING }
            if (a.state.stage != Stage.PLAYING) break
            val other = if (s === a) b else a
            val id = other.state.events.last().id
            val t = System.nanoTime()
            s.play(move(s.state.view!!))
            waitFor("yurish yetib borishi", 40_000, info) { other.state.events.last().id > id }
            total += System.nanoTime() - t
            n++
            if (n == 6) middle()
        }
        waitFor("raund oxiri", 40_000, info) { b.state.result?.fair != null }
        assertEquals(true, b.state.result?.fair)
        assertEquals(a.state.totals, b.state.totals.reversed())
        return total / 1e6 / n
    }

    private fun play(relaysA: List<Relay>, relaysB: List<Relay>, middle: () -> Unit = {}): Double {
        val room = Room(Room.newCode())
        val a = HostSession(room, "Bir") { }
        val b = GuestSession(room, "Ikki") { }
        val ca = OnlineClient(a, relaysA, near = false)
        val cb = OnlineClient(b, relaysB, near = false)
        ca.start()
        cb.start()
        try {
            val ms = round(a, b, { "\nA: ${ca.describe()}\nB: ${cb.describe()}" }, middle)
            cb.leave()
            waitFor("xayrlashuv") { a.state.stage == Stage.LEFT }
            return ms
        } finally {
            ca.close()
            cb.close()
        }
    }

    @Test
    fun throughMosquitto() {
        assumeTrue("mosquitto o'rnatilmagan", hasMosquitto())
        val x = Broker().apply { start() }
        val y = Broker().apply { start() }
        try {
            val tcp = Relay("x", listOf(Endpoint("127.0.0.1", x.tcp, tls = false)))
            val ws = Relay("x-ws", listOf(Endpoint("127.0.0.1", x.ws, tls = false, webSocket = true)))
            val dead = Relay("dead", listOf(Endpoint("127.0.0.1", 1, tls = false)))
            val other = Relay("y", listOf(Endpoint("127.0.0.1", 1, tls = false), Endpoint("127.0.0.1", y.ws, tls = false, webSocket = true)))
            println("TCP va WebSocket: ${play(listOf(tcp), listOf(ws))} ms")
            println("ikki server, biri o'lik: ${play(listOf(dead, tcp, other), listOf(other, dead))} ms")
            // one relay dies in the middle of the game, the other one carries on
            println("server o'chdi: ${play(listOf(tcp, other), listOf(ws, other)) { x.stop() }} ms")
            x.start()
            // the only relay restarts
            println("server qayta yondi: ${play(listOf(tcp), listOf(ws)) { x.stop(); Thread.sleep(1500); x.start() }} ms")
        } finally {
            x.stop()
            y.stop()
        }
    }

    /** Two phones in one Wi-Fi find each other without any server; another room next to them stays apart. */
    @Test
    fun withoutInternet() {
        val code = Room.newCode()
        val stranger = GuestSession(Room(Room.newCode()), "Begona") { }
        val cs = OnlineClient(stranger, emptyList())
        cs.start()
        val a = HostSession(Room(code), "Bir", 3) { }
        val b = GuestSession(Room(code), "Ikki") { }
        val c = GuestSession(Room(code), "Uch") { }
        val clients = listOf(a, b, c).map { OnlineClient(it, emptyList(), think = { r -> uz.burkozel.engine.Game.chooseBotMove(r, 0, 1) }) }
        try {
            val t = System.nanoTime()
            clients.forEach { it.start() }
            waitFor("topishish", 20_000, { clients.joinToString("\n") { it.describe() } }) { listOf(a, b, c).all { it.state.stage == Stage.PLAYING } }
            println("Wi-Fi: uch telefon ${(System.nanoTime() - t) / 1_000_000} ms da topishdi")
            // a player goes away and comes back
            clients[2].reconnect()
            val end = System.currentTimeMillis() + 120_000
            while (a.state.stage == Stage.PLAYING) {
                assertTrue("o'yin to'xtab qoldi\n" + clients.joinToString("\n") { it.describe() }, System.currentTimeMillis() < end)
                for (s in listOf(a, b, c)) s.state.view?.takeIf { it.myTurn && !s.state.sending && s.state.stage == Stage.PLAYING }?.let { s.play(move(it)) }
                Thread.sleep(5)
            }
            for (g in listOf(b, c)) {
                waitFor("raund oxiri") { g.state.result?.fair != null }
                assertEquals(true, g.state.result?.fair)
            }
            assertEquals(Stage.JOINING, stranger.state.stage)
            // one leaves, a bot takes his cards
            clients[2].leave()
            waitFor("xayrlashuv") { a.state.players.any { it.bot } }
            a.ready()
            b.ready()
            waitFor("keyingi raund") { a.state.round == 2 && b.state.round == 2 }
            waitFor("bot yuradi", 40_000) {
                for (s in listOf(a, b)) s.state.view?.takeIf { it.myTurn && !s.state.sending && s.state.stage == Stage.PLAYING }?.let { s.play(move(it)) }
                a.state.stage == Stage.ROUND_END || a.state.stage == Stage.GAME_END
            }
        } finally {
            (clients + cs).forEach { it.close() }
        }
    }

    /** Messages of every length around the borders of the frame formats. */
    @Test
    fun everyLength() {
        assumeTrue("mosquitto o'rnatilmagan", hasMosquitto())
        val x = Broker().apply { start() }
        try {
            for (e in listOf(Endpoint("127.0.0.1", x.tcp, tls = false), Endpoint("127.0.0.1", x.ws, tls = false, webSocket = true))) {
                val got = java.util.concurrent.LinkedBlockingQueue<Int>()
                val link = MqttLink(Relay("x", listOf(e)), "t", { got.add(it.size) }, { })
                link.start()
                waitFor("ulanish") { link.online != null }
                for (n in (0..300).toList() + (16370..16390) + 40_000) {
                    assertTrue(link.publish("t", ByteArray(n)))
                    assertEquals("$e", n, got.poll(5, TimeUnit.SECONDS))
                }
                link.close()
            }
        } finally {
            x.stop()
        }
    }

    /** Every public server alone, then all together. Needs the open internet, so it runs only when asked for. */
    @Test
    fun throughThePublicServers() {
        assumeTrue(System.getProperty("live") == "true" && System.getenv("GITHUB_ACTIONS") != null)
        var good = 0
        for (r in Relays.PUBLIC) for (e in r.endpoints) {
            val one = listOf(Relay(r.name, listOf(e)))
            try {
                println("JONLI $e: yurish o'rtacha ${"%.0f".format(play(one, one))} ms")
                good++
            } catch (x: AssertionError) {
                println("JONLI $e: ISHLAMADI ${x.message?.replace('\n', ' ')}")
            }
        }
        println("JONLI hammasi birga: yurish o'rtacha ${"%.0f".format(play(Relays.PUBLIC, Relays.PUBLIC))} ms")
        assertTrue("birorta ham server ishlamadi", good > 0)
    }
}
