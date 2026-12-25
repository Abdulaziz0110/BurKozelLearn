package uz.burkozel.online

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import uz.burkozel.engine.Cards
import uz.burkozel.engine.Ev
import uz.burkozel.engine.Move
import uz.burkozel.engine.TableView
import java.util.PriorityQueue
import java.util.Random

/** A bad telephone line: messages get lost, doubled, late and out of order. */
internal class BadLine(private val rnd: Random, private val loss: Double, private val maxDelay: Int) {
    private class Letter(val at: Long, val n: Long, val toHost: Boolean, val data: ByteArray)

    private val box = PriorityQueue<Letter>(compareBy({ it.at }, { it.n }))
    private var n = 0L
    var sent = 0
    var biggest = 0
    /** Nothing passes until this moment. */
    var cutUntil = 0L

    fun send(now: Long, toHost: Boolean, data: ByteArray) {
        sent++
        biggest = maxOf(biggest, data.size)
        repeat(if (rnd.nextInt(10) == 0) 2 else 1) {
            if (now >= cutUntil && rnd.nextDouble() >= loss) box.add(Letter(now + 20 + rnd.nextInt(maxDelay), n++, toHost, data))
        }
    }

    fun deliver(now: Long, f: (Boolean, ByteArray) -> Unit) {
        while (box.isNotEmpty() && box.peek().at <= now) box.poll().let { f(it.toHost, it.data) }
    }
}

/** Follows the events of one side and checks that they lead to the table which is shown. */
internal class Follower(private val who: String) {
    private var next = -1
    private var hand = 0L
    private var counts = intArrayOf(0, 0)
    private var valid = false
    var heard = 0
    var gaps = 0

    fun see(s: OnlineState) {
        val v = s.view ?: return
        for (e in s.events) {
            if (next >= 0 && e.id < next) continue
            if (next >= 0 && e.id > next) { valid = false; gaps++ }
            next = e.id + 1
            heard++
            val x = e.ev
            when (x.type) {
                Ev.DEAL -> { valid = true; counts = intArrayOf(5, 5); hand = -1 }
                Ev.LEAD, Ev.UP, Ev.DOWN -> {
                    counts[x.player] -= x.count
                    if (x.player == 1 && x.type == Ev.DOWN) assertEquals("$who yopiq kartani ko'rdi", 0L, x.cards)
                }
                Ev.DRAW, Ev.DRAW_OPEN, Ev.DRAW_LAST -> {
                    counts[x.player]++
                    if (x.player == 1 && x.type == Ev.DRAW) assertEquals("$who raqib olgan kartani ko'rdi", -1, x.card)
                }
                Ev.BURA, Ev.REST -> counts.fill(0)
            }
        }
        if (valid) assertEquals("$who: hodisalar stolga mos emas", v.counts, counts.toList())
    }
}

class SessionTest {
    private fun choose(v: TableView, rnd: Random): Move? {
        if (!v.myTurn) return null
        if (v.canBura()) return Move(Move.BURA, 0)
        if (v.canSwap() && rnd.nextBoolean()) return Move(Move.SWAP, 0)
        val h = Cards.list(v.hand)
        val all = ArrayList<Move>()
        for (sub in 1 until (1 shl h.size)) {
            var m = 0L
            for (i in h.indices) if (sub and (1 shl i) != 0) m = m or Cards.bit(h[i])
            for (t in 0..2) if (v.allows(Move(t, m))) all.add(Move(t, m))
        }
        val up = all.filter { it.type == Move.UP }
        return if (up.isNotEmpty() && rnd.nextInt(4) > 0) up[rnd.nextInt(up.size)] else all[rnd.nextInt(all.size)]
    }

    private inner class Pair(seed: Long, loss: Double, delay: Int) {
        val rnd = Random(seed)
        val room = Room("4829" + (10 + seed % 90))
        var time = 1000L
        val line = BadLine(rnd, loss, delay)
        var hostEye = Follower("mezbon")
        var guestEye = Follower("mehmon")
        var host: Session = HostSession(room, "Abdulaziz") { hostEye.see(it) }
        var guest: Session = GuestSession(room, "Do'stim") { guestEye.see(it) }

        fun step(ms: Long = 50) {
            time += ms
            line.deliver(time) { toHost, d -> (if (toHost) host else guest).receive(d, time) }
            host.outgoing(time)?.let { line.send(time, false, it) }
            guest.outgoing(time)?.let { line.send(time, true, it) }
        }

        fun until(limitMs: Long, f: () -> Boolean) {
            val end = time + limitMs
            while (!f()) {
                assertTrue("vaqt tugadi: ${host.state.stage} ${guest.state.stage} ${host.state.round}/${guest.state.round} qo'l ${host.state.view?.turn}/${guest.state.view?.turn}", time < end)
                step()
            }
        }

        fun act() {
            for (s in listOf(host, guest)) {
                val o = s.state
                if (o.stage == Stage.PLAYING && !o.sending && rnd.nextInt(6) == 0) o.view?.let { v -> choose(v, rnd)?.let { s.play(it) } }
                if ((o.stage == Stage.ROUND_END || o.stage == Stage.GAME_END) && !o.meReady && rnd.nextInt(10) == 0) s.ready()
            }
        }

        fun same() {
            val a = host.state
            val b = guest.state
            assertEquals(a.totals, b.totals.reversed())
            assertEquals(a.wins, b.wins.reversed())
            assertEquals(a.result?.points, b.result?.points?.reversed())
            assertEquals(a.result?.penalties, b.result?.penalties?.reversed())
            assertEquals(a.round, b.round)
        }
    }

    private fun playGames(p: Pair, games: Int, everyStep: () -> Unit = {}) {
        var rounds = 0
        var lastKey = 0
        val end = p.time + 3_000_000
        while (p.host.state.game <= games) {
            assertTrue("o'yin tugamadi: ${p.host.state.stage}/${p.guest.state.stage}", p.time < end)
            p.step()
            p.act()
            everyStep()
            val a = p.host.state
            val b = p.guest.state
            val key = a.game * 100 + a.round
            if (a.result != null && b.result != null && a.game == b.game && a.round == b.round && lastKey != key) {
                lastKey = key
                rounds++
                p.same()
                assertEquals("tekshiruv", true, b.result?.fair)
                assertEquals(120, a.result?.points?.sum())
                if (a.stage == Stage.GAME_END) assertTrue(a.totals.maxOrNull()!! >= 12) else assertTrue(a.totals.all { it < 12 })
            }
        }
        assertTrue(rounds >= games)
    }

    @Test
    fun goodLine() {
        val p = Pair(1, 0.0, 60)
        assertEquals(Stage.WAITING, p.host.state.stage)
        assertNull("yolg'iz mezbon gapirmaydi", p.host.outgoing(p.time))
        playGames(p, 3)
        assertEquals(0, p.guestEye.gaps)
        assertTrue("xabar ${p.line.biggest} bayt", p.line.biggest < 2500)
        assertEquals("Abdulaziz", p.guest.state.friend?.name)
        assertEquals("Do'stim", p.host.state.friend?.name)
    }

    @Test
    fun terribleLine() {
        for (seed in 2L..9L) playGames(Pair(seed, 0.35, 2500), 2)
    }

    @Test
    fun connectionBreaks() {
        val p = Pair(20, 0.05, 300)
        var seenOffline = 0
        playGames(p, 2) {
            if (p.time > p.line.cutUntil + 40_000 && p.rnd.nextInt(400) == 0) p.line.cutUntil = p.time + 15_000 + p.rnd.nextInt(30_000)
            if (p.host.state.friend?.online == false) seenOffline++
        }
        assertTrue(seenOffline > 0)
    }

    /** Any of the phones may kill the application at any moment. */
    @Test
    fun restartsAnywhere() {
        var restarts = 0
        for (seed in 30L..37L) {
            val p = Pair(seed, 0.1, 400)
            playGames(p, 2) {
                if (p.rnd.nextInt(120) == 0) {
                    p.host.save()?.let { d ->
                        p.hostEye = Follower("mezbon")
                        p.host = Session.restore(d, "Abdulaziz") { p.hostEye.see(it) } ?: throw AssertionError("mezbon tiklanmadi")
                        restarts++
                    }
                }
                if (p.rnd.nextInt(120) == 0) {
                    p.guest.save()?.let { d ->
                        p.guestEye = Follower("mehmon")
                        p.guest = Session.restore(d, "Do'stim") { p.guestEye.see(it) } ?: throw AssertionError("mehmon tiklanmadi")
                        restarts++
                    }
                }
            }
        }
        assertTrue("$restarts", restarts > 50)
    }

    @Test
    fun thirdPersonIsRefused() {
        val p = Pair(40, 0.0, 50)
        p.until(20_000) { p.host.state.stage == Stage.PLAYING && p.guest.state.stage == Stage.PLAYING }
        val third = GuestSession(p.room, "Uchinchi") { }
        repeat(100) {
            p.step()
            third.outgoing(p.time)?.let { p.host.receive(it, p.time) }
            p.host.outgoing(p.time)?.let { third.receive(it, p.time); p.guest.receive(it, p.time) }
        }
        assertEquals(Stage.BUSY, third.state.stage)
        assertNull("begona kartani ko'rdi", third.state.view)
        assertEquals("Do'stim", p.host.state.friend?.name)
        assertEquals(Stage.PLAYING, p.guest.state.stage)
    }

    @Test
    fun leaving() {
        val p = Pair(41, 0.0, 50)
        p.until(20_000) { p.guest.state.stage == Stage.PLAYING }
        val bye = p.guest.leave()
        assertNotNull(bye)
        p.host.receive(bye!!, p.time)
        assertEquals(Stage.LEFT, p.host.state.stage)
        assertNull(p.host.save())
        val q = Pair(42, 0.0, 50)
        q.until(20_000) { q.guest.state.stage == Stage.PLAYING }
        q.guest.receive(q.host.leave()!!, q.time)
        assertEquals(Stage.LEFT, q.guest.state.stage)
    }

    @Test
    fun reactionsAndAbsence() {
        val p = Pair(43, 0.0, 50)
        p.until(20_000) { p.guest.state.stage == Stage.PLAYING }
        p.guest.react(3)
        p.until(5_000) { p.host.state.reactId == 1 && p.host.state.react == 3 }
        p.host.react(2)
        p.host.react(5)
        p.until(5_000) { p.guest.state.reactId == 2 && p.guest.state.react == 5 }
        p.host.setAway(true)
        p.until(5_000) { p.guest.state.friend?.away == true }
        p.host.setAway(false)
        p.until(5_000) { p.guest.state.friend?.away == false }
        p.line.cutUntil = p.time + 60_000
        p.until(20_000) { p.host.state.friend?.online == false && p.guest.state.friend?.online == false }
        p.until(80_000) { p.host.state.friend?.online == true && p.guest.state.friend?.online == true }
    }

    /** A host with a changed application can not deal himself the cards he likes. */
    @Test
    fun dishonestHostIsCaught() {
        var caught = 0
        for (k in 0L until 12L) {
            val p = Pair(60 + k, 0.0, 50)
            p.until(20_000) { p.guest.state.stage == Stage.PLAYING }
            val f = HostSession::class.java.getDeclaredField("round").apply { isAccessible = true }
            val r = f.get(p.host) as uz.burkozel.engine.Round
            // swaps a card of his hand with a card deep in the stock
            val c = Cards.lowest(r.hand[0])
            val s = r.stock[20]
            r.hand[0] = (r.hand[0] and Cards.bit(c).inv()) or Cards.bit(s)
            r.stock[20] = c
            val end = p.time + 2_000_000
            while (p.guest.state.result?.fair == null) {
                assertTrue(p.time < end)
                p.step()
                p.act()
            }
            if (p.guest.state.result?.fair == false) caught++
        }
        // it stays unnoticed only when the changed card never came into play
        assertTrue("12 tadan $caught", caught >= 10)
    }

    @Test
    fun illegalMovesAreIgnored() {
        val p = Pair(45, 0.0, 50)
        p.until(20_000) { p.guest.state.stage == Stage.PLAYING && p.host.state.stage == Stage.PLAYING }
        val before = p.host.state.view
        // a forged message: a move out of turn with cards the guest does not have
        val f = GuestSession::class.java.getDeclaredField("pending").apply { isAccessible = true }
        f.set(p.guest, WireMove(99, 1, 1, 0, Move(Move.LEAD, before!!.hand and -before.hand)))
        repeat(60) { p.step() }
        assertEquals(before.hand, p.host.state.view?.hand)
        assertEquals(before.counts, p.host.state.view?.counts)
        assertFalse(p.guest.state.sending)
    }

    @Test
    fun rubbishDoesNoHarm() {
        val p = Pair(46, 0.0, 50)
        p.until(20_000) { p.guest.state.stage == Stage.PLAYING }
        val rnd = Random(5)
        val good = p.guest.outgoing(p.time + 10_000)!!
        val plain = p.room.open(good, toHost = true)!!
        assertNull(p.room.open(good, toHost = false))
        assertNull(Room("111111").open(good, toHost = true))
        for (i in 0 until 3000) {
            val b = if (i % 3 == 0) ByteArray(rnd.nextInt(200)).also { rnd.nextBytes(it) } else plain.copyOf(rnd.nextInt(plain.size + 1)).also { if (it.isNotEmpty()) it[rnd.nextInt(it.size)] = rnd.nextInt(256).toByte() }
            if (b.size >= 9 && b[0].toInt() == Wire.VERSION) System.arraycopy(plain, 1, b, 1, 8.coerceAtMost(b.size - 1))
            p.guest.receive(p.room.seal(b, toHost = false), p.time)
            if (b.isEmpty() || b[0].toInt() != Wire.VERSION || i % 3 == 0) p.host.receive(p.room.seal(b, toHost = true), p.time)
        }
        p.host.receive(p.room.seal(byteArrayOf(9), toHost = true), p.time)
        assertEquals(Stage.VERSION, p.host.state.stage)
        p.until(20_000) { p.host.state.stage == Stage.PLAYING }
        for (i in 0 until 500) assertTrue(Session.restore(ByteArray(rnd.nextInt(80)).also { rnd.nextBytes(it) }, "x") { } == null || true)
    }

    @Test
    fun codes() {
        repeat(200) { assertTrue(Room.isCode(Room.newCode())) }
        assertEquals("482913", Room.findCode("Burkozel o'ynaymiz! Kod: 482 913\nhttps://github.com/Abdulaziz0110/x/v2.0.12345678"))
        assertEquals("482913", Room.findCode("482913"))
        assertNull(Room.findCode("12345 yoki 1234567"))
        assertFalse(Room.isCode("12a456"))
    }

    @Test
    fun deckIsFair() {
        val a = FairDeck.newSeed()
        val b = FairDeck.newSeed()
        assertArrayEquals(FairDeck.deck(a, b, 1, 1), FairDeck.deck(a, b, 1, 1))
        assertFalse(FairDeck.deck(a, b, 1, 1).contentEquals(FairDeck.deck(a, b, 1, 2)))
        // every card visits every place about equally often
        val n = 36_000
        val seen = Array(36) { IntArray(36) }
        val key = ByteArray(FairDeck.SEED)
        for (i in 0 until n) {
            key[0] = i.toByte(); key[1] = (i shr 8).toByte(); key[2] = (i shr 16).toByte()
            val d = FairDeck.deck(key, b, 1, 1)
            assertEquals(36, d.toSet().size)
            for (p in 0 until 36) seen[p][d[p]]++
        }
        val chi = seen.sumOf { row -> row.sumOf { (it - n / 36.0) * (it - n / 36.0) / (n / 36.0) } }
        assertTrue("chi2=$chi", chi in 1000.0..1480.0) // 35 x 35 = 1225 degrees of freedom
    }
}
