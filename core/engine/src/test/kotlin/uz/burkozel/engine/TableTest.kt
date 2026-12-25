package uz.burkozel.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Random

class TableTest {
    /** A viewer who only listens to the events must arrive at the same table as the real one. */
    private class Listener(val n: Int, val seat: Int, r: Round) {
        var hand = r.hand[seat]
        val counts = IntArray(n) { r.handSize }
        val piles = IntArray(n)
        val table = IntArray(n)
        var stock = r.stockLeft()
        var trump = r.trump
        var open = r.trumpCard

        fun hear(e: Ev) {
            when (e.type) {
                Ev.LEAD, Ev.UP, Ev.DOWN -> {
                    if (e.type != Ev.DOWN || e.player == 0) assertEquals(e.count, Cards.count(e.cards)) else assertEquals("yopiq karta ko'rindi", 0L, e.cards)
                    table[e.player] = e.count
                    counts[e.player] -= e.count
                    if (e.player == 0) hand = hand and e.cards.inv()
                }
                Ev.TAKE -> {
                    assertEquals(table.sum(), e.count)
                    piles[e.player] += e.count
                    table.fill(0)
                }
                Ev.DRAW, Ev.DRAW_OPEN, Ev.DRAW_LAST -> {
                    if (e.type == Ev.DRAW && e.player != 0) assertEquals("olingan karta ko'rindi", -1, e.card)
                    if (e.type == Ev.DRAW_OPEN) assertEquals(open, e.card)
                    if (e.type == Ev.DRAW_LAST) trump = Cards.suit(e.card)
                    stock--
                    counts[e.player]++
                    if (e.player == 0) hand = hand or Cards.bit(e.card)
                }
                Ev.SWAP -> {
                    assertEquals(open, e.card)
                    val six = Cards.card(Cards.suit(open), Cards.SIX)
                    if (e.player == 0) hand = (hand or Cards.bit(open)) and Cards.bit(six).inv()
                    open = six
                }
                Ev.BURA -> {
                    piles[e.player] += counts.sum() + stock
                    counts.fill(0); stock = 0; hand = 0
                }
                Ev.REST -> {
                    piles[e.player] += e.count
                    counts[e.player] = 0
                    if (e.player == 0) hand = 0
                }
            }
        }
    }

    @Test
    fun eventsLeadToTheSameTable() {
        val rnd = Random(21)
        val ai = Ai(Random(22))
        var lasts = 0
        var swaps = 0
        var rests = 0
        for (g in 0 until 3000) {
            val n = 2 + g % 3
            val r = Round()
            r.deal(rnd, n, n == 4 && g % 2 == 0, rnd.nextInt(n))
            val plain = r.copy()
            val ears = List(n) { Listener(n, it, r) }
            while (!r.over) {
                // half of the moves are random, so that rare situations also happen
                val moves = Ai.candidates(r, r.turn)
                val m = if (rnd.nextBoolean()) moves[rnd.nextInt(moves.size)] else ai.heuristic(r, r.turn)
                for (v in 0 until n) {
                    val view = TableView.of(r, v)
                    assertEquals(r.turn == v, view.myTurn)
                    if (v == r.turn) for (x in moves) assertTrue("ko'rinish $x ni taqiqladi", view.allows(x))
                }
                Ai.apply(plain, plain.turn, m)
                val heard = Events.apply(r, m)
                assertEquals("qoida o'zgardi", plain.taken.toList(), r.taken.toList())
                assertEquals(plain.hand.toList(), r.hand.toList())
                for (v in 0 until n) {
                    heard[v].forEach { ears[v].hear(it) }
                    val view = TableView.of(r, v)
                    val e = ears[v]
                    assertEquals(view.hand, e.hand)
                    assertEquals(view.counts, e.counts.toList())
                    assertEquals(view.piles, e.piles.toList())
                    assertEquals(view.stockLeft, e.stock)
                    assertEquals(view.trump, e.trump)
                    if (view.trickActive) assertEquals(view.playedCount, e.table.toList())
                }
                for (e in heard[0]) when (e.type) { Ev.DRAW_LAST -> lasts++; Ev.SWAP -> swaps++; Ev.REST -> rests++ }
            }
        }
        // everybody always draws the same number of cards, so nobody is ever left alone with cards
        assertEquals(0, rests)
        assertTrue("$lasts $swaps", lasts > 1000 && swaps > 20)
    }

    /** The view allows exactly what the rules allow, for every subset of cards. */
    @Test
    fun viewKnowsTheRules() {
        val rnd = Random(31)
        val ai = Ai(Random(32))
        for (g in 0 until 250) {
            val n = 2 + g % 3
            val r = Round()
            r.deal(rnd, n, false, 0)
            while (!r.over) {
                val v = TableView.of(r, r.turn)
                val h = Cards.list(r.hand[r.turn])
                for (sub in 0 until (1 shl h.size)) {
                    var m = 0L
                    for (i in h.indices) if (sub and (1 shl i) != 0) m = m or Cards.bit(h[i])
                    for (t in 0..2) assertEquals(Ai.isLegal(r, r.turn, Move(t, m)), v.allows(Move(t, m)))
                }
                assertEquals(r.canSwap(r.turn), v.canSwap())
                assertEquals(r.canDeclareBura(r.turn), v.canBura())
                Ai.apply(r, r.turn, ai.heuristic(r, r.turn))
            }
        }
    }

    /** Nothing in the view depends on the cards the viewer has not seen. */
    @Test
    fun viewHidesSecrets() {
        val rnd = Random(41)
        val ai = Ai(Random(42))
        val other = Round()
        for (g in 0 until 600) {
            val r = Scenarios.play(rnd, 2, false, rnd.nextInt(12)).round
            if (r.over) continue
            if (!ai.determinize(r, 0, other)) continue
            other.leader = r.leader
            val a = TableView.of(r, 0)
            // determinize also changes face-down cards lying on the table, the viewer must not notice
            assertEquals(a, TableView.of(other, 0))
        }
    }
}
