package uz.burkozel.games

import uz.burkozel.engine.Move
import java.util.Random

/**
 * To'qqizlik: all cards are dealt, 9 g'isht begins. Every suit grows from its nine up to the tuz and down to the six.
 * Who can lay a card has to. The first without cards wins, the others write down what they still hold.
 */
class Nine(rules: Rules) : Plain(rules) {
    /** Lowest and highest value that lies there, 0 while the nine is missing. */
    private val lo = IntArray(4)
    private val hi = IntArray(4)
    private var winner = -1

    fun start(d: IntArray) {
        deck(d, 36 / n)
        turn = (0 until n).first { Pack.has(hands[it], FIRST) }
    }

    private fun fits(): Long {
        if (lo[Pack.GISHT] == 0) return Pack.bit(FIRST)
        var m = 0L
        for (s in 0 until 4) {
            if (lo[s] == 0) {
                m = m or Pack.bit(Pack.card(s, 9))
                continue
            }
            if (lo[s] > 6) m = m or Pack.bit(Pack.card(s, lo[s] - 1))
            if (hi[s] < Pack.ACE) m = m or Pack.bit(Pack.card(s, hi[s] + 1))
        }
        return m
    }

    override fun moves(): List<Move> {
        if (over) return emptyList()
        val m = fits() and hands[turn]
        return if (m == 0L) listOf(Move(PASS, 0L)) else Pack.list(m).map { Move(PUT, Pack.bit(it)) }
    }

    override fun apply(m: Move) {
        val p = turn
        if (m.type == PASS) {
            scene(Say.PASS, p)
            lacks[p] = lacks[p] or fits()
            turn = next(p)
            return
        }
        val c = java.lang.Long.numberOfTrailingZeros(m.mask)
        val s = Pack.suit(c)
        val v = Pack.value(c)
        scene()
        move(c, Place.HAND + p, Place.TABLE, s * 9 + v - 6)
        hands[p] = hands[p] and m.mask.inv()
        if (lo[s] == 0) {
            lo[s] = v
            hi[s] = v
        } else if (v < lo[s]) lo[s] = v else hi[s] = v
        if (hands[p] == 0L) {
            winner = p
            over = true
        } else turn = next(p)
    }

    private fun lying(): Long {
        var m = 0L
        for (s in 0 until 4) if (lo[s] > 0) for (v in lo[s]..hi[s]) m = m or Pack.bit(Pack.card(s, v))
        return m
    }

    override fun look(viewer: Int): Board = Board(
        Kind.NINE, n, false, 0, hands[viewer], List(n) { Pack.count(hands[(viewer + it) % n]) }, Pack.list(lying()).map { Spot(it, Pack.suit(it) * 9 + Pack.value(it) - 6) },
        0, -1, List(n) { 0 }, 0, (turn - viewer + n) % n, over, -1, emptyList(), if (turn == viewer) moves() else emptyList(),
    )

    override fun copy(): Nine = Nine(rules).also { o ->
        o.base(this)
        for (i in 0 until 4) {
            o.lo[i] = lo[i]
            o.hi[i] = hi[i]
        }
        o.winner = winner
    }

    override fun guess(viewer: Int, rnd: Random): Deal = copy().also { it.redeal(viewer, unknown(viewer, lying()), rnd) }

    override fun quick(rnd: Random): Move {
        val list = moves()
        if (list.size == 1) return list[0]
        val h = hands[turn]
        return list.maxByOrNull { m ->
            val c = java.lang.Long.numberOfTrailingZeros(m.mask)
            val s = Pack.suit(c)
            val v = Pack.value(c)
            var x = rnd.nextDouble()
            // a card that opens the way for my own ones goes first, one that only helps the others waits
            for (o in Pack.list(Pack.ofSuit(h and m.mask.inv(), s))) {
                val w = Pack.value(o)
                if (v == 9 || v < 9 && w < v || v > 9 && w > v) x += 2.0 + Math.abs(w - 9) * 0.5
            }
            if (v == 6 || v == Pack.ACE) x += 1.5
            x
        } ?: list[0]
    }

    override fun gain(side: Int) = Pack.count(hands[side])
    override fun worth(seat: Int): Double {
        val others = (0 until n).filter { it != seat }.map { gain(it) }.average()
        return (if (seat == winner) 7.0 else -3.0) + (others - gain(seat)) * 0.8
    }

    companion object {
        const val PUT = 0
        const val PASS = 1
        val FIRST = Pack.card(Pack.GISHT, 9)
    }
}
