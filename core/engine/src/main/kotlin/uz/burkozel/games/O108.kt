package uz.burkozel.games

import uz.burkozel.engine.Move
import java.util.Random

/**
 * 108: lay a card of the same suit or value. 6 = the next one takes one card and misses his turn, 7 = two, qirol pika = four, tuz = he only misses it,
 * 8 = the same player goes on, dama goes on anything and orders a suit. What stays in the hand is a penalty.
 *
 * Board.info = 1 when a card has already been drawn in this turn, number of cards played, 1 when the same player goes on after an eight.
 */
class O108(rules: Rules) : Plain(rules) {
    private val pile = ArrayList<Int>()
    private var order = -1
    private var drawn = false
    private var again = false
    private var idle = 0
    private var mixes = 0
    private var winner = -1
    private var last = -1

    fun start(d: IntArray, first: Int) {
        deck(d, HAND)
        pile.add(stock[at++])
        move(pile[0], Place.STOCK, Place.TABLE)
        turn = first % n
    }

    private fun top() = pile.last()
    private fun suit() = if (order >= 0) order else Pack.suit(top())
    private fun queen(c: Int) = Pack.value(c) == Pack.QUEEN
    private fun fit(c: Int) = queen(c) || Pack.suit(c) == suit() || Pack.value(c) == Pack.value(top())

    /** A fitting card has to be played; only a dama may be kept. */
    private fun must() = Pack.list(hands[turn]).any { fit(it) && !queen(it) }

    override fun moves(): List<Move> {
        val out = ArrayList<Move>()
        if (over) return out
        Pack.each(hands[turn]) { c -> if (fit(c)) { if (queen(c)) for (s in 0 until 4) out.add(Move(PUT, Pack.bit(c), s + 1)) else out.add(Move(PUT, Pack.bit(c))) } }
        if (!must()) out.add(if (drawn || left == 0 && pile.size == 1) Move(PASS, 0L) else Move(DRAW, 0L))
        return out
    }

    /** The played cards become a new stock; everybody can check the order because it follows from the cards themselves. */
    private fun mix() {
        if (left > 0 || pile.size < 2) return
        val t = pile.removeAt(pile.size - 1)
        val a = pile.toIntArray()
        pile.clear()
        pile.add(t)
        var seed = 77L + mixes++
        for (c in a) seed = seed * 1_000_003 + c
        shuffle(a, Random(seed))
        stock = a
        at = 0
        scene(Say.SHUFFLE, 0, a.size)
    }

    private fun draw(p: Int, k: Int) {
        for (i in 0 until k) {
            mix()
            if (left == 0) return
            val c = take(p)
            move(c, Place.STOCK, Place.HAND + p, seen = 1 shl p)
        }
    }

    override fun apply(m: Move) {
        val p = turn
        when (m.type) {
            DRAW -> {
                scene()
                lack(p)
                draw(p, 1)
                idle = 0
                drawn = true
                // nothing to play after it either: the turn goes on by itself
                if (Pack.list(hands[p]).none { fit(it) }) {
                    scene(Say.PASS, p)
                    pass()
                }
                return
            }
            PASS -> {
                scene(Say.PASS, p)
                lack(p)
                idle++
                if (idle >= n) finish(-1) else pass()
                return
            }
        }
        idle = 0
        val c = java.lang.Long.numberOfTrailingZeros(m.mask)
        scene()
        hands[p] = hands[p] and m.mask.inv()
        pile.add(c)
        move(c, Place.HAND + p, Place.TABLE, 0, pile.size - 1)
        order = -1
        drawn = false
        again = false
        if (queen(c)) {
            order = m.arg - 1
            scene(Say.SUIT, p, order)
        }
        if (hands[p] == 0L) {
            finish(p)
            last = c
            return
        }
        val q = next(p)
        val v = Pack.value(c)
        val k = when {
            v == 6 -> 1
            v == 7 -> 2
            c == KING -> 4
            else -> 0
        }
        when {
            k > 0 -> {
                scene(Say.SKIP, q, k)
                draw(q, k)
                turn = next(q)
            }
            v == Pack.ACE -> {
                scene(Say.SKIP, q)
                turn = next(q)
            }
            v == 8 -> again = true
            else -> turn = q
        }
    }

    private fun lack(p: Int) {
        var m = 0L
        for (c in 0 until 36) if (fit(c) && !queen(c)) m = m or Pack.bit(c)
        lacks[p] = m
    }

    private fun pass() {
        drawn = false
        again = false
        turn = next(turn)
    }

    private fun finish(w: Int) {
        winner = w
        over = true
    }

    override fun look(viewer: Int): Board {
        fun turned(p: Int) = (p - viewer + n) % n
        // two cards are enough to see what has been covered
        val from = maxOf(0, pile.size - 2)
        return Board(
            Kind.O108, n, false, rules.variant, hands[viewer], List(n) { Pack.count(hands[(viewer + it) % n]) },
            (from until pile.size).map { Spot(pile[it], 0, it) }, left, -1, List(n) { 0 }, from, turned(turn), over, suit(),
            listOf(if (drawn) 1 else 0, pile.size, if (again) 1 else 0), if (turn == viewer) moves() else emptyList(),
        )
    }

    override fun copy(): O108 = O108(rules).also { o ->
        o.base(this)
        o.pile.addAll(pile)
        o.order = order
        o.drawn = drawn
        o.again = again
        o.idle = idle
        o.mixes = mixes
        o.winner = winner
        o.last = last
    }

    override fun guess(viewer: Int, rnd: Random): Deal = copy().also { it.redeal(viewer, unknown(viewer, pile.fold(0L) { a, c -> a or Pack.bit(c) }), rnd) }

    override fun quick(rnd: Random): Move {
        val list = moves()
        val h = hands[turn]
        val near = (0 until n).any { it != turn && Pack.count(hands[it]) <= 2 }
        var best = list[0]
        var bestV = -1e9
        for (m in list) {
            var v = rnd.nextDouble()
            if (m.type == PUT) {
                val c = java.lang.Long.numberOfTrailingZeros(m.mask)
                val rest = h and m.mask.inv()
                v += 20 + cost(c) + if (Pack.value(c) in 6..7 || c == KING || Pack.value(c) == Pack.ACE) (if (near) 14 else 4) else 0
                if (queen(c)) v += (if (rest == 0L) 60 else if (Pack.count(h) <= 2) 6 else -14) + Pack.count(Pack.ofSuit(rest, m.arg - 1)) * 3
                // an eight needs a continuation
                if (Pack.value(c) == 8 && Pack.list(rest).none { queen(it) || Pack.suit(it) == Pack.suit(c) || Pack.value(it) == 8 }) v -= 12
            }
            if (v > bestV) {
                bestV = v
                best = m
            }
        }
        return best
    }

    override fun gain(side: Int): Int {
        if (side == winner) return if (last >= 0 && queen(last)) -(if (Pack.suit(last) == Pack.PIKA) 40 else 20) else 0
        return penalty(hands[side])
    }

    override fun worth(seat: Int): Double {
        val others = (0 until n).filter { it != seat }.map { gain(it) }.average()
        return ((others - gain(seat)) / 3.0).coerceIn(-15.0, 15.0) + if (seat == winner) 3.0 else 0.0
    }

    companion object {
        const val PUT = 0
        const val DRAW = 1
        const val PASS = 2
        const val HAND = 4
        val KING = Pack.card(Pack.PIKA, Pack.KING)

        /** Penalty for what has stayed in the hand. */
        fun penalty(hand: Long): Int {
            val l = Pack.list(hand)
            if (l.size == 1 && Pack.value(l[0]) == Pack.QUEEN) return if (Pack.suit(l[0]) == Pack.PIKA) 40 else 20
            return l.sumOf { cost(it) }
        }

        fun cost(c: Int) = when (Pack.value(c)) {
            Pack.ACE -> 11
            Pack.KING -> 4
            Pack.QUEEN -> 3
            Pack.JACK -> 2
            else -> Pack.value(c)
        }
    }
}
