package uz.burkozel.games

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import uz.burkozel.engine.Ai
import uz.burkozel.engine.Cards
import uz.burkozel.engine.Move
import uz.burkozel.engine.Round
import java.util.Random

class GamesTest {
    private val news = listOf(
        Rules(Kind.DURAK, 2), Rules(Kind.DURAK, 3, variant = Durak.PUSH), Rules(Kind.DURAK, 4, variant = Durak.PUSH), Rules(Kind.DURAK, 2, variant = Durak.PUSH),
        Rules(Kind.O108, 2), Rules(Kind.O108, 3), Rules(Kind.O108, 4),
        Rules(Kind.PIRRA, 2), Rules(Kind.PIRRA, 3, variant = Pirra.CLEAN), Rules(Kind.PIRRA, 4), Rules(Kind.PIRRA, 4, true, Pirra.CLEAN),
        Rules(Kind.ISHON, 2), Rules(Kind.ISHON, 3), Rules(Kind.ISHON, 4),
        Rules(Kind.NINE, 2), Rules(Kind.NINE, 3), Rules(Kind.NINE, 4),
    )

    private fun deck(r: Rules, rnd: Random) = IntArray(r.pack) { it }.also { Plain.shuffle(it, rnd) }

    /** The picture a screen would build from the movements alone. */
    private class Screen(b: Board) {
        var hand = b.hand
        val counts = b.counts.toMutableList()
        val table = b.table.toMutableList()
        var stock = b.stock
        var open = b.open
        val piles = b.piles.toMutableList()
        var heap = b.heap

        fun follow(f: Flow, kind: Kind) {
            for (s in f.shifts) {
                when (s.from) {
                    in 0..3 -> {
                        counts[s.from]--
                        if (s.from == 0) hand = hand and Pack.bit(s.card).inv()
                    }
                    Place.TABLE -> {
                        val at = table.indexOfFirst { s.card >= 0 && it.card == s.card }.let { if (it >= 0) it else table.indexOfFirst { x -> x.card < 0 } }
                        assertTrue("stolda yo'q: $s $table", at >= 0)
                        table.removeAt(at)
                    }
                    Place.STOCK -> stock--
                    Place.OPEN -> open = -1
                }
                when (s.to) {
                    in 0..3 -> {
                        counts[s.to]++
                        if (s.to == 0) hand = hand or Pack.bit(s.card)
                    }
                    in 4..7 -> piles[s.to - 4]++
                    Place.OPEN -> open = s.card
                    Place.TABLE -> table.add(Spot(if (kind == Kind.ISHON && s.slot == 0) -1 else s.card, s.slot, s.layer))
                    Place.HEAP -> heap++
                }
            }
            if (kind == Kind.O108 && f.note == Say.SHUFFLE) stock = -1
        }
    }

    @Test
    fun cardsOfTheFullPack() {
        assertEquals(52, (0 until 4).flatMap { s -> (2..14).map { Pack.card(s, it) } }.toSet().size)
        for (c in 0 until 52) assertEquals(c, Pack.card(Pack.suit(c), Pack.value(c)))
        assertEquals(Cards.ACE, Pack.card(1, 14) % 9)
        assertEquals(Cards.TEN, Pack.card(1, 10) % 9)
    }

    @Test
    fun everyGameIsPlayedToTheEndAndShownTruly() {
        val rnd = Random(7)
        for (r in news) repeat(150) { round ->
            val d = r.deal(deck(r, rnd), rnd.nextInt(r.n)) as Plain
            val opening = d.opening()
            val empty = (d.look(0) as Board).let { it.copy(hand = 0, counts = List(r.n) { 0 }, table = emptyList(), stock = r.pack, open = -1, heap = 0) }
            val screens = List(r.n) { v ->
                Screen(empty).also { s ->
                    for (f in opening[v]) s.follow(f as Flow, r.kind)
                    val b = d.look(v) as Board
                    assertEquals("$r tarqatish", b.hand, s.hand)
                    assertEquals(b.counts, s.counts)
                    assertEquals(b.table.size, s.table.size)
                    assertEquals(b.stock, s.stock)
                    assertEquals(b.open, s.open)
                    assertEquals(b.heap, s.heap)
                }
            }
            var steps = 0
            while (!d.over) {
                assertTrue("$r tugamayapti", steps++ < 900)
                val p = d.turn
                val list = d.moves()
                assertTrue("$r yurish yo'q", list.isNotEmpty())
                for (m in list) assertTrue("$r $m", d.legal(m))
                for (v in 0 until r.n) {
                    val b = d.look(v) as Board
                    assertEquals(v == p, b.myTurn)
                    if (v == p) for (m in list) assertTrue("$r $m", b.allows(m))
                }
                // half of the time anything legal, half of the time a quick move
                val m = if (round % 2 == 0) list[rnd.nextInt(list.size)] else d.copy().quick(rnd)
                assertTrue("$r noqonuniy $m", d.legal(m))
                val seen = d.play(m)
                for (v in 0 until r.n) {
                    for (f in seen[v]) screens[v].follow(f as Flow, r.kind)
                    val b = d.look(v) as Board
                    val s = screens[v]
                    assertEquals("$r qo'l", b.hand, s.hand)
                    assertEquals("$r sonlar", b.counts, s.counts)
                    if (r.kind == Kind.O108) assertEquals(b.table.last().card, s.table.last().card) else {
                        assertEquals("$r stol", b.table.map { it.card to if (r.kind == Kind.ISHON) 0 else it.slot }.sortedBy { it.toString() }, s.table.map { it.card to if (r.kind == Kind.ISHON) 0 else it.slot }.sortedBy { it.toString() })
                        assertEquals("$r koloda", b.stock, s.stock)
                        assertEquals("$r heap", b.heap, s.heap)
                    }
                    assertEquals("$r uyum", b.piles, s.piles)
                    assertEquals("$r ochiq", b.open, s.open)
                }
            }
            val totals = IntArray(4)
            r.add(totals, d)
            if (r.kind == Kind.PIRRA) assertTrue("${totals.toList()}", totals.take(r.sides).sum() >= 3)
            if (r.kind == Kind.PIRRA) assertEquals(52, (0 until r.sides).sumOf { d.points(it) })
        }
    }

    /** What a player shows or is told never contains a hidden card. */
    @Test
    fun nothingHiddenIsTold() {
        val rnd = Random(3)
        for (r in news) repeat(20) {
            val d = r.deal(deck(r, rnd), 0) as Plain
            while (!d.over) {
                val before = d.copy() as Plain
                val seen = d.play(d.copy().quick(rnd))
                for (v in 0 until r.n) for (f in seen[v]) for (s in (f as Flow).shifts) {
                    if (s.card < 0) continue
                    val drawn = s.from == Place.STOCK && s.to in 1..3
                    assertFalse("$r begona karta ko'rindi: $s", drawn)
                    if (r.kind == Kind.ISHON && s.from in 1..3 && s.to == Place.TABLE) error("berk karta ko'rindi")
                    assertTrue(before.full and Pack.bit(s.card) != 0L)
                }
            }
        }
    }

    @Test
    fun guessKeepsWhatIsSeen() {
        val rnd = Random(11)
        for (r in news) repeat(25) {
            val d = r.deal(deck(r, rnd), 0)
            val stop = rnd.nextInt(25)
            var k = 0
            while (!d.over && k++ < stop) d.apply(d.copy().quick(rnd))
            if (d.over) return@repeat
            val p = d.turn
            val g = d.guess(p, rnd)
            assertEquals("$r", d.look(p), g.look(p))
            Brain(rnd).finish(g)
            assertTrue("$r", g.over)
        }
    }

    @Test
    fun thinkingHelps() {
        val rnd = Random(5)
        for (r in listOf(Rules(Kind.DURAK, 2), Rules(Kind.O108, 2), Rules(Kind.PIRRA, 2), Rules(Kind.NINE, 3), Rules(Kind.ISHON, 2))) {
            var sum = 0.0
            val games = if (r.kind == Kind.NINE) 900 else 300
            repeat(games) { g ->
                val d = r.deal(deck(r, rnd), g)
                val me = g % r.n
                while (!d.over) d.apply(if (d.turn == me) Brain(rnd).evaluate(d.copy(), if (r.kind == Kind.NINE) 40 else 14, 0).let { if (it.moves.size > 1) it.best else d.moves()[0] } else d.copy().quick(rnd))
                sum += d.worth(me) - (0 until r.n).filter { it != me }.map { d.worth(it) }.average()
            }
            println("${r.kind}: ${sum / games}")
            assertTrue("${r.kind} ${sum / games}", sum > 0)
        }
    }

    // ------------------------------------------------------------------ rules of every game
    private fun c(s: String): Int {
        val suit = "PCGH".indexOf(s.last())
        val v = when (val x = s.dropLast(1)) { "V" -> 11; "D" -> 12; "K" -> 13; "T" -> 14; else -> x.toInt() }
        return Pack.card(suit, v)
    }

    private fun m(vararg s: String) = s.fold(0L) { a, x -> a or Pack.bit(c(x)) }

    /** A deck that begins with the given hands (one card to each player in turn) and goes on with the given cards. */
    private fun stacked(r: Rules, hands: List<List<String>>, then: List<String> = emptyList(), last: String? = null): IntArray {
        val head = ArrayList<Int>()
        for (i in hands[0].indices) for (h in hands) head.add(c(h[i]))
        head.addAll(then.map { c(it) })
        val end = listOfNotNull(last?.let { c(it) })
        return (head + (0 until r.pack).filter { it !in head && it !in end } + end).toIntArray()
    }

    @Test
    fun whoCanBeatHasTo() {
        val r = Round()
        // pika is led; the other holds a higher pika
        r.dealFixed(IntArray(36) { it }, 2, false, 0)
        r.hand[0] = Cards.maskOf(Cards.card(0, 1))
        r.hand[1] = Cards.maskOf(Cards.card(0, 5), Cards.card(1, 0))
        r.trump = 3
        r.lead(0, Cards.maskOf(Cards.card(0, 1)))
        assertFalse(r.isLegalResponse(1, Cards.maskOf(Cards.card(1, 0)), false))
        assertFalse(r.isLegalResponse(1, Cards.maskOf(Cards.card(0, 5)), false))
        assertTrue(r.isLegalResponse(1, Cards.maskOf(Cards.card(0, 5)), true))
        assertTrue(Ai.candidates(r, 1).all { it.type == Move.UP })
        // without an answer the cards go face down
        r.hand[1] = Cards.maskOf(Cards.card(1, 0), Cards.card(2, 8))
        assertTrue(Ai.candidates(r, 1).all { it.type == Move.DOWN })
        // onto the trick of the partner it is free
        r.teams = true
        r.n = 4
        r.best = 3
        r.hand[1] = Cards.maskOf(Cards.card(0, 5), Cards.card(1, 0))
        assertTrue(r.isLegalResponse(1, Cards.maskOf(Cards.card(1, 0)), false))
    }

    @Test
    fun durakPushAndTake() {
        val r = Rules(Kind.DURAK, 3, variant = Durak.PUSH)
        val d = r.deal(
            stacked(r, listOf(listOf("6P", "7C", "8C", "9C", "VC", "DC"), listOf("7P", "7G", "8P", "9P", "VP", "DP"), listOf("TP", "TC", "8G", "9G", "VG", "DG")), last = "KP"), 0,
        ) as Durak
        assertEquals(Pack.PIKA, d.trump)
        assertEquals(0, d.turn)
        d.apply(Move(Durak.PUT, m("7C")))
        assertTrue(Move(Durak.SEND, m("7G")) in d.moves())
        assertTrue(Move(Durak.BEAT, m("TP"), 0) !in d.moves())
        d.apply(Move(Durak.SEND, m("7G")))
        assertEquals(2, d.turn)
        d.apply(Move(Durak.BEAT, m("TC"), 0))
        d.apply(Move(Durak.BEAT, m("8G"), 1))
        // the new attacker may throw first: 7, 8 or tuz
        assertEquals(1, d.turn)
        d.apply(Move(Durak.PUT, m("8P")))
        d.apply(Move(Durak.TAKE, 0))
        while (d.turn != 0 || d.moves().any { it.type == Durak.PASS }) d.apply(Move(Durak.PASS, 0))
        assertEquals("olgan o'yinchi navbatini yo'qotadi", 0, d.turn)
        assertTrue(Pack.count(d.hands[2]) > 6)
    }

    @Test
    fun effectsOf108() {
        val r = Rules(Kind.O108, 2)
        fun game(a: List<String>, b: List<String>, top: String) = r.deal(stacked(r, listOf(a, b), listOf(top)), 0) as O108
        var d = game(listOf("7P", "8P", "DC", "TP"), listOf("6C", "9C", "VC", "VH"), "9P")
        d.apply(Move(O108.PUT, m("7P")))
        assertEquals("7: raqib 2 ta oladi va yurmaydi", 6, Pack.count(d.hands[1]))
        assertEquals(0, d.turn)
        d.apply(Move(O108.PUT, m("8P")))
        assertEquals("8: yana o'zi", 0, d.turn)
        d.apply(Move(O108.PUT, m("TP")))
        assertEquals("tuz: o'tkazadi", 0, d.turn)
        d.apply(Move(O108.PUT, m("DC"), Pack.GISHT + 1))
        assertTrue(d.over)
        assertEquals("oxirgi dama", -20, d.gain(0))
        d = game(listOf("KP", "8C", "DP", "TC"), listOf("6C", "9C", "VC", "VH"), "9P")
        assertTrue("mos karta bo'lsa, olib bo'lmaydi", d.moves().none { it.type == O108.DRAW })
        d.apply(Move(O108.PUT, m("KP")))
        assertEquals(8, Pack.count(d.hands[1]))
        assertEquals(40, O108.penalty(m("DP")))
        assertEquals(20, O108.penalty(m("DH")))
        assertEquals(14, O108.penalty(m("DH", "TH")))
        val t = intArrayOf(100, 90, 0, 0)
        r.add(t, object : Deal(r) {
            override val turn = 0
            override val over = true
            override fun moves() = emptyList<Move>()
            override fun play(m: Move) = emptyList<List<Act>>()
            override fun apply(m: Move) = Unit
            override fun opening() = emptyList<List<Act>>()
            override fun look(viewer: Int) = d.look(viewer)
            override fun copy() = this
            override fun guess(viewer: Int, rnd: Random) = this
            override fun quick(rnd: Random) = Move(0, 0)
            override fun gain(side: Int) = if (side == 0) 8 else 20
            override fun worth(seat: Int) = 0.0
        })
        assertEquals("aynan 108 kuyadi", 0, t[0])
        assertTrue(r.finished(t))
        assertEquals(1, r.loser(t))
    }

    @Test
    fun capturesOfPirra() {
        val table = m("2C", "3P", "5H", "TG", "VG", "VP")
        assertEquals(setOf(m("5H"), m("2C", "3P")), Pirra.captures(c("5G"), table).toSet())
        assertEquals(setOf(m("VG"), m("VP")), Pirra.captures(c("VH"), table).toSet())
        assertEquals(setOf(m("2C", "3P", "5H")), Pirra.captures(c("10H"), table).toSet())
        assertEquals(setOf(m("TG")), Pirra.captures(c("TH"), table).toSet())
        assertTrue(Pirra.captures(c("DH"), table).isEmpty())
    }

    @Test
    fun liesAreCaught() {
        val r = Rules(Kind.ISHON, 3)
        val rnd = Random(2)
        var liars = 0
        repeat(200) {
            val d = r.deal(deck(r, rnd), 0) as Ishon
            val h = d.hands[0]
            val c = Pack.list(h)[0]
            val name = (6..14).first { it != Pack.value(c) }
            val move = Move(Ishon.PUT, Pack.bit(c), name)
            if (!d.legal(move)) return@repeat
            d.apply(move)
            assertEquals(1, d.turn)
            d.apply(Move(Ishon.CALL, 0))
            if (d.over) return@repeat
            liars++
            assertEquals("yolg'onchi uyumni oladi", 1, d.turn)
        }
        assertTrue(liars > 100)
    }
}
