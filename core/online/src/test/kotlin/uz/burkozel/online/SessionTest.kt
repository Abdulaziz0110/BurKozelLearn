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
import uz.burkozel.games.Board
import uz.burkozel.games.Durak
import uz.burkozel.games.Ishon
import uz.burkozel.games.Kind
import uz.burkozel.games.Look
import uz.burkozel.games.Pack
import uz.burkozel.games.Pirra
import uz.burkozel.games.Rules
import java.util.PriorityQueue
import java.util.Random

/** A bad telephone line: messages get lost, doubled, late and out of order. */
internal class BadLine(private val rnd: Random, private val loss: Double, private val maxDelay: Int) {
    private class Letter(val at: Long, val n: Long, val data: ByteArray)

    private val box = PriorityQueue<Letter>(compareBy({ it.at }, { it.n }))
    private var n = 0L
    var biggest = 0
    /** Nothing passes until this moment. */
    var cutUntil = 0L

    fun send(now: Long, data: ByteArray) {
        biggest = maxOf(biggest, data.size)
        repeat(if (rnd.nextInt(10) == 0) 2 else 1) {
            if (now >= cutUntil && rnd.nextDouble() >= loss) box.add(Letter(now + 20 + rnd.nextInt(maxDelay), n++, data))
        }
    }

    fun deliver(now: Long, f: (ByteArray) -> Unit) {
        while (box.isNotEmpty() && box.peek().at <= now) f(box.poll().data)
    }
}

/** Follows the events of one side and checks that they lead to the table which is shown. */
internal class Follower(private val who: String) {
    private var next = -1
    private var counts = IntArray(4)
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
                Ev.DEAL -> { valid = true; counts = IntArray(4) { if (it < v.n) v.handSize else 0 } }
                Ev.LEAD, Ev.UP, Ev.DOWN -> {
                    counts[x.player] -= x.count
                    if (x.player != 0 && x.type == Ev.DOWN) assertEquals("$who yopiq kartani ko'rdi", 0L, x.cards)
                }
                Ev.DRAW, Ev.DRAW_OPEN, Ev.DRAW_LAST -> {
                    counts[x.player]++
                    if (x.player != 0 && x.type == Ev.DRAW) assertEquals("$who raqib olgan kartani ko'rdi", -1, x.card)
                }
                Ev.BURA, Ev.REST -> if (x.type == Ev.BURA) counts.fill(0) else counts[x.player] = 0
            }
        }
        // after a bura the others still hold their cards
        if (valid && !(v.over && v.buraPlayer >= 0)) assertEquals("$who: hodisalar stolga mos emas", v.counts, counts.take(v.n))
    }
}

class SessionTest {
    private fun choose(l: Look, rnd: Random): Move? {
        if (l is TableView) return choose(l, rnd)
        val b = l as Board
        if (!b.myTurn) return null
        if (b.kind == Kind.ISHON && (b.moves.isEmpty() || b.moves.none { it.type == Ishon.BELIEVE } && rnd.nextInt(3) > 0)) {
            // mostly honest: otherwise the pile never gets small
            val name = if (b.info[0] > 0) b.info[0] else (6..14).filter { b.info[3] shr it and 1 == 0 }.maxByOrNull { Pack.count(Pack.of(b.hand, it)) } ?: 6
            val own = Pack.of(b.hand, name)
            return Move(Ishon.PUT, if (own != 0L) own else Pack.bit(Pack.list(b.hand)[0]), name)
        }
        return b.moves[rnd.nextInt(b.moves.size)]
    }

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

    /** A host and his guests; every guest has his own line in both directions. */
    private inner class Desk(seed: Long, val n: Int, val teams: Boolean, loss: Double, delay: Int, guests: Int = n - 1, val rules: Rules = Rules(Kind.BURKOZEL, n, teams)) {
        val rnd = Random(seed)
        val room = Room("4829" + (10 + seed % 90))
        var time = 1000L
        val names = listOf("Abdulaziz", "Do'stim", "Uchinchi", "To'rtinchi")
        val to = List(n) { BadLine(rnd, loss, delay) }
        val from = List(n) { BadLine(rnd, loss, delay) }
        val eyes = Array(n) { Follower(names[it]) }
        var host: HostSession = HostSession(room, names[0], rules) { eyes[0].see(it) }
        val guests = ArrayList<GuestSession?>()

        init {
            repeat(guests) { this.guests.add(guest(it + 1)) }
        }

        val guest: GuestSession get() = guests[0] as GuestSession
        val all: List<Session> get() = listOf<Session>(host) + guests.filterNotNull()

        fun guest(i: Int) = GuestSession(room, names[i]) { eyes[i].see(it) }

        fun step(ms: Long = 50) {
            time += ms
            for ((i, g) in guests.withIndex()) {
                from[i].deliver(time) { host.receive(it, time) }
                to[i].deliver(time) { g?.receive(it, time) }
            }
            for (m in host.outgoing(time)) for (i in guests.indices) to[i].send(time, m)
            for ((i, g) in guests.withIndex()) g?.outgoing(time)?.forEach { from[i].send(time, it) }
            host.botTask(time)?.let { t -> choose(t.deal.look(t.deal.turn), rnd)?.let { host.botMove(t, it) } }
        }

        fun until(limitMs: Long, f: () -> Boolean) {
            val end = time + limitMs
            while (!f()) {
                assertTrue("vaqt tugadi: " + all.joinToString { "${it.state.stage} ${it.state.round} ${it.state.look?.turn}" }, time < end)
                step()
            }
        }

        fun act() {
            for (s in all) {
                val o = s.state
                if (o.stage == Stage.PLAYING && !o.sending && rnd.nextInt(6) == 0) o.look?.let { v -> choose(v, rnd)?.let { s.play(it) } }
                if ((o.stage == Stage.ROUND_END || o.stage == Stage.GAME_END) && !o.meReady && rnd.nextInt(10) == 0) s.ready()
            }
        }

        /** Seat of a guest at the table of the host: the guests may come in any order. */
        private fun seat(o: OnlineState): Int = o.players.size - o.players.indexOfFirst { it.name == names[0] }

        fun same(b: OnlineState) {
            val a = host.state
            val by = if (teams) seat(b) % 2 else seat(b)
            fun turn(l: List<Int>?) = l?.indices?.map { l[(it + by) % l.size] }
            assertEquals(turn(a.totals), b.totals)
            assertEquals(turn(a.goats), b.goats)
            assertEquals(turn(a.result?.points), b.result?.points)
            assertEquals(turn(a.result?.penalties), b.result?.penalties)
            if (a.stage == Stage.GAME_END) assertEquals(a.result?.kozel, b.result?.kozel?.let { (it + by) % b.totals.size })
            assertEquals(a.round, b.round)
            assertEquals(List(n) { a.players[(it + seat(b)) % n].name }, b.players.map { it.name })
        }
    }

    private fun playGames(p: Desk, games: Int, fair: Boolean = true, everyStep: () -> Unit = {}) {
        var rounds = 0
        val seen = HashSet<String>()
        val end = p.time + 6_000_000
        val last = p.host.state.game + games - 1
        while (p.host.state.game <= last) {
            assertTrue("o'yin tugamadi: " + p.all.joinToString { it.state.stage.name }, p.time < end)
            p.step()
            p.act()
            everyStep()
            val a = p.host.state
            for (g in p.guests.filterNotNull()) {
                val b = g.state
                if (a.result == null || b.result == null || a.game != b.game || a.round != b.round || !seen.add("${a.game} ${a.round} ${b.players[0].name}")) continue
                rounds++
                p.same(b)
                if (fair) assertEquals("tekshiruv", true, b.result?.fair) else assertTrue("halol mezbon ayblandi", b.result?.fair != false)
                if (p.rules.kind == Kind.BURKOZEL) assertEquals(120, a.result?.points?.sum())
                assertEquals(a.stage == Stage.GAME_END, p.rules.finished(a.totals.toIntArray()))
            }
        }
        assertTrue("$rounds", rounds > 0)
    }

    @Test
    fun goodLine() {
        for ((n, teams) in listOf(2 to false, 3 to false, 4 to false, 4 to true)) {
            val p = Desk(1, n, teams, 0.0, 60)
            assertEquals(Stage.WAITING, p.host.state.stage)
            assertTrue("yolg'iz mezbon gapirmaydi", p.host.outgoing(p.time).isEmpty())
            if (teams) {
                p.until(20_000) { p.guests.all { it?.state?.stage == Stage.LOBBY } && p.host.state.players.none { it.empty } }
                p.host.begin()
            }
            playGames(p, 2)
            for (i in 1 until n) assertEquals(0, p.eyes[i].gaps)
            assertTrue("$n kishi: xabar ${p.to[0].biggest} bayt", p.to[0].biggest < 3200)
            println("$n kishi, jamoa $teams: eng katta xabar ${p.to[0].biggest} bayt")
        }
    }

    /** The other games over a bad line, with the phones being closed now and then. */
    @Test
    fun everyGame() {
        val all = listOf(
            Rules(Kind.DURAK, 2, variant = Durak.PUSH), Rules(Kind.DURAK, 4), Rules(Kind.O108, 2), Rules(Kind.O108, 3), Rules(Kind.PIRRA, 2, variant = Pirra.CLEAN), Rules(Kind.PIRRA, 4, true),
            Rules(Kind.ISHON, 2), Rules(Kind.ISHON, 4), Rules(Kind.NINE, 3),
        )
        for ((i, r) in all.withIndex()) {
            val p = Desk(50L + i, r.n, r.teams, 0.12, 500, rules = r)
            if (r.teams) {
                p.until(60_000) { p.guests.all { it?.state?.stage == Stage.LOBBY } && p.host.state.players.none { it.empty } }
                p.host.begin()
            }
            playGames(p, 1) {
                if (p.rnd.nextInt(400) == 0) p.host.save()?.let { d -> p.host = Session.restore(d, "Abdulaziz") { } as? HostSession ?: throw AssertionError("$r tiklanmadi") }
            }
            assertEquals(r, p.guest.state.rules)
            println("$r: eng katta xabar ${p.to[0].biggest} bayt")
            assertTrue("$r ${p.to[0].biggest}", p.to[0].biggest < 12_000)
        }
    }

    @Test
    fun terribleLine() {
        for (seed in 2L..9L) playGames(Desk(seed, 2, false, 0.35, 2500), 2)
        for (seed in 2L..7L) playGames(Desk(seed, 3 + (seed % 2).toInt(), false, 0.3, 1500), 1)
    }

    @Test
    fun connectionBreaks() {
        for (n in 2..4) {
            val p = Desk(20L + n, n, false, 0.05, 300)
            var seenOffline = 0
            var bots = 0
            // with more than two a bot plays for the one who is silent for long: not every round can be checked by everybody
            playGames(p, 2, fair = n == 2) {
                for (i in 0 until n - 1) if (p.time > p.to[i].cutUntil + 40_000 && p.rnd.nextInt(if (seenOffline == 0) 40 else 400) == 0) {
                    // the first silence is long enough for a bot, the others are of any length
                    p.to[i].cutUntil = p.time + if (bots == 0) 75_000 else 15_000 + p.rnd.nextInt(60_000)
                    p.from[i].cutUntil = p.to[i].cutUntil
                }
                if (p.host.state.players.any { !it.online }) seenOffline++
                if (p.host.state.players.any { it.bot }) bots++
            }
            assertTrue(seenOffline > 0)
            assertEquals(n > 2, bots > 0)
        }
    }

    /** Any of the phones may kill the application at any moment. */
    @Test
    fun restartsAnywhere() {
        var restarts = 0
        for (seed in 30L..41L) {
            val n = 2 + (seed % 3).toInt()
            val p = Desk(seed, n, false, 0.1, 400)
            playGames(p, if (n == 2) 2 else 1) {
                if (p.rnd.nextInt(120) == 0) {
                    p.host.save()?.let { d ->
                        p.eyes[0] = Follower("mezbon")
                        p.host = Session.restore(d, "Abdulaziz") { p.eyes[0].see(it) } as? HostSession ?: throw AssertionError("mezbon tiklanmadi")
                        restarts++
                    }
                }
                for (i in p.guests.indices) if (p.rnd.nextInt(120) == 0) {
                    p.guests[i]?.save()?.let { d ->
                        p.eyes[i + 1] = Follower(p.names[i + 1])
                        p.guests[i] = Session.restore(d, p.names[i + 1]) { p.eyes[i + 1].see(it) } as? GuestSession ?: throw AssertionError("mehmon tiklanmadi")
                        restarts++
                    }
                }
            }
        }
        assertTrue("$restarts", restarts > 50)
    }

    /** One friend and two bots, then the same in teams. */
    @Test
    fun botsFillTheTable() {
        for (teams in listOf(false, true)) {
            val p = Desk(50, 4, teams, 0.05, 200, guests = 1)
            p.host.begin()
            assertEquals("yolg'iz boshlab bo'lmaydi", Stage.WAITING, p.host.state.stage)
            p.until(20_000) { p.guest.state.stage == Stage.LOBBY && p.host.state.friends.isNotEmpty() }
            assertEquals(listOf(Player.Kind.HUMAN, Player.Kind.EMPTY, Player.Kind.EMPTY, Player.Kind.HUMAN), p.guest.state.players.map { it.kind })
            // the partner sits opposite
            p.host.swap(1, 2)
            p.until(20_000) { p.guest.state.players[2].name == "Abdulaziz" }
            p.host.begin()
            assertEquals(2, p.host.state.players.count { it.bot })
            assertEquals(setOf("Bot 1", "Bot 2"), p.host.state.players.filter { it.bot }.map { it.name }.toSet())
            playGames(p, 2)
            assertEquals(teams, p.guest.state.teams)
            if (teams) assertEquals(2, p.guest.state.totals.size)
        }
    }

    @Test
    fun someoneLeavesAndAnotherComes() {
        val p = Desk(51, 3, false, 0.0, 50)
        p.until(20_000) { p.all.all { it.state.stage == Stage.PLAYING } }
        repeat(100) { p.step(); p.act() }
        val leaver = p.guests[1] as GuestSession
        for (m in leaver.leave()) p.host.receive(m, p.time)
        p.guests[1] = null
        assertEquals(1, p.host.state.players.count { it.bot })
        assertFalse(p.host.state.stage == Stage.LEFT)
        val rounds = p.host.state.round
        val end = p.time + 2_000_000
        while (p.host.state.round == rounds && p.host.state.game == 1) {
            assertTrue(p.time < end)
            p.step()
            p.act()
        }
        // the code still works: the newcomer gets the seat of the bot
        val late = GuestSession(p.room, "Kechikkan") { }
        p.guests[1] = late
        p.until(20_000) { late.state.view != null && p.host.state.players.none { it.bot } }
        assertTrue(p.host.state.players.any { it.name == "Kechikkan" })
        p.until(5_000) { p.guest.state.players.any { it.name == "Kechikkan" } }
        playGames(p, 2, fair = false)
        // the last friend leaves: there is nobody to play with
        for (g in p.guests.filterNotNull()) for (m in g.leave()) p.host.receive(m, p.time)
        assertEquals(Stage.LEFT, p.host.state.stage)
        assertTrue(p.host.state.gone.isNotEmpty())
    }

    @Test
    fun silentGuestIsReplacedUntilHeReturns() {
        val p = Desk(52, 3, false, 0.0, 50)
        p.until(20_000) { p.all.all { it.state.stage == Stage.PLAYING } }
        p.to[1].cutUntil = p.time + 100_000
        p.from[1].cutUntil = p.time + 100_000
        p.until(Session.SILENT_MS + 3_000) { p.host.state.players.any { !it.online } }
        assertTrue(p.host.state.players.none { it.bot })
        p.until(Session.REPLACE_MS) { p.host.state.players.any { it.bot } }
        val name = p.host.state.players.first { it.bot }.name
        assertTrue(name in p.names)
        val end = p.time + 200_000
        while (p.host.state.players.any { it.bot }) {
            assertTrue(p.time < end)
            p.step()
            p.act()
        }
        p.until(5_000) { p.guests[1]?.state?.players?.get(0)?.bot == false && p.guests[1]?.state?.stage == p.host.state.stage }
        playGames(p, 1, fair = false)
    }

    /** With three at the table nobody can hold up the others after a round. */
    @Test
    fun slowGuestIsNotWaitedForForever() {
        val p = Desk(53, 3, false, 0.0, 50)
        val lazy = p.guests[1]
        val end = p.time + 3_000_000
        fun go(until: () -> Boolean) {
            while (!until()) {
                assertTrue(p.time < end)
                p.step()
                for (s in p.all) {
                    val o = s.state
                    if (o.stage == Stage.PLAYING && !o.sending) o.look?.let { v -> choose(v, p.rnd)?.let { s.play(it) } }
                }
            }
        }
        go { p.host.state.stage == Stage.ROUND_END }
        val t = p.time
        p.host.ready()
        p.guest.ready()
        go { p.host.state.round == 2 }
        assertTrue("${p.time - t}", p.time - t in Session.WAIT_READY_MS - 2000..Session.WAIT_READY_MS + 5000)
        assertFalse(lazy?.state?.meReady == true)
    }

    @Test
    fun thirdPersonIsRefused() {
        val p = Desk(40, 2, false, 0.0, 50)
        p.until(20_000) { p.host.state.stage == Stage.PLAYING && p.guest.state.stage == Stage.PLAYING }
        val third = GuestSession(p.room, "Uchinchi") { }
        repeat(100) {
            p.step()
            for (m in third.outgoing(p.time)) p.host.receive(m, p.time)
            for (m in p.host.outgoing(p.time)) { third.receive(m, p.time); p.guest.receive(m, p.time) }
        }
        assertEquals(Stage.BUSY, third.state.stage)
        assertNull("begona kartani ko'rdi", third.state.view)
        assertEquals("Do'stim", p.host.state.friend?.name)
        assertEquals(Stage.PLAYING, p.guest.state.stage)
    }

    /** Everybody at the table knows the code. It must not be enough to look into the cards of another guest or to speak for him. */
    @Test
    fun guestsCanNotReadOrReplaceEachOther() {
        val p = Desk(54, 3, false, 0.0, 50)
        p.until(20_000) { p.all.all { it.state.stage == Stage.PLAYING } }
        p.host.setAway(true)
        val letters = p.host.outgoing(p.time)
        assertEquals(2, letters.size)
        val a = p.guests[0] as GuestSession
        val b = p.guests[1] as GuestSession
        fun <T> field(o: Any, name: String): T {
            @Suppress("UNCHECKED_CAST")
            return o.javaClass.getDeclaredField(name).apply { isAccessible = true }.get(o) as T
        }
        val idA: Long = field(a, "guestId")
        val keyB: javax.crypto.spec.SecretKeySpec = field(b, "key")
        val forA = letters.map { Wire.open(p.room.open(it, toHost = false) ?: throw AssertionError()) }.first { it.guestId == idA }
        assertNull("boshqa mehmonning xati ochildi", Aes.open(keyB, forA.body, toHost = false))
        // B speaks in the name of A with a key of his own
        val fake = PairKeys.new()
        val hostKey = fake.with(forA.pub) ?: throw AssertionError()
        val bye = Wire.write(GuestMsg("Do'stim", false, true, 0, 0, 0, ByteArray(0), 0, null, 0, 0))
        p.host.receive(p.room.seal(Wire.write(Envelope(idA, fake.pub, true, Aes.seal(hostKey, bye, toHost = true))), toHost = true), p.time)
        p.host.receive(p.room.seal(Wire.write(Envelope(idA, fake.pub, false, bye)), toHost = true), p.time)
        val keysA: PairKeys = field(a, "keys")
        p.host.receive(p.room.seal(Wire.write(Envelope(idA, keysA.pub, false, bye)), toHost = true), p.time)
        assertTrue("begona mehmon nomidan gapirdi", p.host.state.players.none { it.bot })
        // and B pretends to be the host
        val before = a.state
        val lie = p.room.seal(Wire.write(Envelope(idA, fake.pub, true, Aes.seal(fake.with(keysA.pub) ?: throw AssertionError(), ByteArray(40), toHost = false))), toHost = false)
        a.receive(lie, p.time)
        assertEquals(before.view, a.state.view)
        playGames(p, 1)
    }

    @Test
    fun leaving() {
        val p = Desk(41, 2, false, 0.0, 50)
        p.until(20_000) { p.guest.state.stage == Stage.PLAYING }
        val bye = p.guest.leave()
        assertEquals(1, bye.size)
        assertTrue(p.guest.leave().isEmpty())
        p.host.receive(bye[0], p.time)
        assertEquals(Stage.LEFT, p.host.state.stage)
        assertEquals("Do'stim", p.host.state.gone)
        assertNull(p.host.save())
        val q = Desk(42, 4, false, 0.0, 50)
        q.until(20_000) { q.all.all { it.state.stage == Stage.PLAYING } }
        val end = q.host.leave()
        assertEquals(3, end.size)
        for (g in q.guests.filterNotNull()) {
            end.forEach { g.receive(it, q.time) }
            assertEquals(Stage.LEFT, g.state.stage)
            assertEquals("Abdulaziz", g.state.gone)
        }
    }

    /** A guest who leaves before the game frees his seat. */
    @Test
    fun leavingTheLobby() {
        val p = Desk(55, 3, false, 0.0, 50, guests = 1)
        p.until(20_000) { p.guest.state.stage == Stage.LOBBY }
        assertEquals(1, p.host.state.friends.size)
        p.guest.leave().forEach { p.host.receive(it, p.time) }
        assertEquals(Stage.WAITING, p.host.state.stage)
        assertEquals(0, p.host.state.friends.size)
    }

    @Test
    fun reactionsAndAbsence() {
        for (n in 2..3) {
            val p = Desk(43, n, false, 0.0, 50)
            fun hostIn(s: Session) = s.state.players.first { it.name == "Abdulaziz" }
            fun guestIn(s: Session) = s.state.players.first { it.name == "Do'stim" }
            val others = { p.guests.filterNotNull() }
            p.until(20_000) { p.all.all { it.state.stage == Stage.PLAYING } }
            p.guest.react(3)
            p.until(5_000) { p.all.all { guestIn(it).reactId == 1 && guestIn(it).react == 3 } }
            p.host.react(2)
            p.host.react(5)
            p.until(5_000) { p.all.all { hostIn(it).reactId == 2 && hostIn(it).react == 5 } }
            p.host.setAway(true)
            p.until(5_000) { others().all { hostIn(it).away } }
            p.host.setAway(false)
            p.until(5_000) { others().none { hostIn(it).away } }
            p.guest.setAway(true)
            p.until(5_000) { p.all.all { guestIn(it).away } }
            p.guest.setAway(false)
            p.until(5_000) { p.all.none { guestIn(it).away } }
            for (l in p.to + p.from) l.cutUntil = p.time + 30_000
            p.until(20_000) { others().all { !hostIn(it).online } && p.host.state.friends.none { it.online } }
            p.until(50_000) { others().all { hostIn(it).online } && p.host.state.friends.all { it.online } }
        }
    }

    /** A host with a changed application can not deal himself the cards he likes. */
    @Test
    fun dishonestHostIsCaught() {
        var caught = 0
        for (k in 0L until 12L) {
            val p = Desk(60 + k, if (k % 3 == 0L) 3 else 2, false, 0.0, 50)
            p.until(20_000) { p.all.all { it.state.stage == Stage.PLAYING } }
            val f = HostSession::class.java.getDeclaredField("round").apply { isAccessible = true }
            val r = (f.get(p.host) as uz.burkozel.games.Goat).round
            // swaps a card of his hand with a card deep in the stock
            val c = Cards.lowest(r.hand[0])
            val s = r.stock[18]
            r.hand[0] = (r.hand[0] and Cards.bit(c).inv()) or Cards.bit(s)
            r.stock[18] = c
            val end = p.time + 2_000_000
            while (p.guest.state.result?.fair == null) {
                assertTrue(p.time < end)
                p.step()
                p.act()
            }
            if (p.guest.state.result?.fair == false) caught++
        }
        // it stays unnoticed only when a bura has ended the round before the changed card came into play
        assertTrue("12 tadan $caught", caught >= 7)
    }

    @Test
    fun illegalMovesAreIgnored() {
        val p = Desk(45, 2, false, 0.0, 50)
        p.until(20_000) { p.guest.state.stage == Stage.PLAYING && p.host.state.stage == Stage.PLAYING }
        val before = p.host.state.view ?: throw AssertionError()
        // a forged message: a move out of turn with cards the guest does not have
        val f = GuestSession::class.java.getDeclaredField("pending").apply { isAccessible = true }
        f.set(p.guest, WireMove(99, 1, 1, 0, Move(Move.LEAD, before.hand and -before.hand)))
        repeat(60) { p.step() }
        assertEquals(before.hand, p.host.state.view?.hand)
        assertEquals(before.counts, p.host.state.view?.counts)
        assertFalse(p.guest.state.sending)
    }

    @Test
    fun rubbishDoesNoHarm() {
        val p = Desk(46, 2, false, 0.0, 50)
        p.until(20_000) { p.guest.state.stage == Stage.PLAYING }
        val rnd = Random(5)
        val good = p.guest.outgoing(p.time + 10_000)[0]
        val plain = p.room.open(good, toHost = true) ?: throw AssertionError()
        assertNull(p.room.open(good, toHost = false))
        assertNull(Room("111111").open(good, toHost = true))
        for (i in 0 until 3000) {
            val b = if (i % 3 == 0) ByteArray(rnd.nextInt(200)).also { rnd.nextBytes(it) } else plain.copyOf(rnd.nextInt(plain.size + 1)).also { if (it.isNotEmpty()) it[rnd.nextInt(it.size)] = rnd.nextInt(256).toByte() }
            p.guest.receive(p.room.seal(b, toHost = false), p.time)
            p.host.receive(p.room.seal(b, toHost = true), p.time)
        }
        // the messages themselves, damaged by somebody who has the right key
        for (i in 0 until 3000) {
            val b = ByteArray(rnd.nextInt(300)).also { rnd.nextBytes(it) }
            for (f in listOf<(ByteArray) -> Any>({ Wire.readGuest(it) }, { Wire.readHost(it) }, { Wire.open(it) })) {
                try {
                    f(b)
                } catch (e: java.io.IOException) {
                    // as it should be
                } catch (e: IllegalArgumentException) {
                    // the same
                }
            }
        }
        p.host.receive(p.room.seal(byteArrayOf(9), toHost = true), p.time)
        assertEquals(Stage.VERSION, p.host.state.stage)
        p.until(20_000) { p.host.state.stage == Stage.PLAYING }
        for (i in 0 until 500) Session.restore(ByteArray(rnd.nextInt(80)).also { rnd.nextBytes(it); if (it.isNotEmpty()) it[0] = (3 + i % 2).toByte() }, "x") { }
    }

    /** Version 2.0 speaks another language: both sides have to say "update the application" and not stay silent. */
    @Test
    fun oldVersionIsRecognized() {
        val room = Room("482911")
        val host = HostSession(room, "A") { }
        host.receive(room.seal(byteArrayOf(1, 0, 0, 0, 0, 0, 0, 0, 7, 0, 1, 65), toHost = true), 5_000)
        assertEquals(Stage.VERSION, host.state.stage)
        val guest = GuestSession(room, "B") { }
        guest.receive(room.seal(byteArrayOf(1, 0, 0, 0, 0, 0, 0, 0, 7), toHost = false), 5_000)
        assertEquals(Stage.VERSION, guest.state.stage)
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
