package uz.burkozel.games

import uz.burkozel.engine.Move
import java.util.Random

/**
 * Pirra: 52 cards, four in a hand and four on the table. A card takes one of the same value or several that make it up together (tuz = 1);
 * valet, dama and qirol take only their own kind. Most cards = 2, most chillak = 1, 2 chillak = 1, 10 g'isht = 1.
 *
 * Board.info = cleaned tables of every seat, then the seat that has taken last (-1 = nobody); after the end the parts of the score of every side.
 */
class Pirra(rules: Rules) : Plain(rules) {
    private val table = ArrayList<Int>()
    private val slots = ArrayList<Int>()
    val piles = LongArray(4)
    private val cleans = IntArray(4)
    private var lastTaker = -1
    private var first = 0

    fun start(d: IntArray, leader: Int) {
        first = leader % n
        deck(d, 4)
        for (i in 0 until 4) stock[at++].let { c -> move(c, Place.STOCK, Place.TABLE, lay(c)) }
        turn = first
    }

    private fun lay(c: Int): Int {
        var s = 0
        while (s in slots) s++
        table.add(c)
        slots.add(s)
        return s
    }

    private fun lying() = table.fold(0L) { a, c -> a or Pack.bit(c) }

    override fun moves(): List<Move> {
        val out = ArrayList<Move>()
        if (over) return out
        val t = lying()
        Pack.each(hands[turn]) { c ->
            val all = captures(c, t)
            if (all.isEmpty()) out.add(Move(LAY, Pack.bit(c))) else for (x in all) out.add(Move(TAKE, x or Pack.bit(c)))
        }
        return out
    }

    override fun apply(m: Move) {
        val p = turn
        val c = java.lang.Long.numberOfTrailingZeros(m.mask and hands[p])
        hands[p] = hands[p] and Pack.bit(c).inv()
        scene()
        if (m.type == LAY) {
            move(c, Place.HAND + p, Place.TABLE, lay(c))
        } else {
            val got = m.mask and Pack.bit(c).inv()
            val last = left == 0 && (0 until n).all { hands[it] == 0L }
            // the card first lies down on the one it takes
            val at = slots[table.indexOfFirst { Pack.has(got, it) }]
            move(c, Place.HAND + p, Place.TABLE, at, 1)
            val clean = got == lying() && !last
            scene(if (clean) Say.CLEAN else Say.NOTHING, p)
            move(c, Place.TABLE, Place.PILE + p)
            Pack.each(got) { x ->
                move(x, Place.TABLE, Place.PILE + p)
                val i = table.indexOf(x)
                table.removeAt(i)
                slots.removeAt(i)
            }
            piles[p] = piles[p] or m.mask
            if (clean) cleans[p]++
            lastTaker = p
        }
        turn = next(p)
        if ((0 until n).any { hands[it] != 0L }) return
        if (left > 0) {
            scene()
            for (i in 0 until n) {
                val q = (first + i) % n
                repeat(4) { move(take(q), Place.STOCK, Place.HAND + q, seen = 1 shl q) }
            }
            turn = first
            return
        }
        if (table.isNotEmpty() && lastTaker >= 0) {
            scene()
            for (x in table) {
                move(x, Place.TABLE, Place.PILE + lastTaker)
                piles[lastTaker] = piles[lastTaker] or Pack.bit(x)
            }
            table.clear()
            slots.clear()
        }
        over = true
    }

    private fun pile(side: Int) = if (rules.teams) piles[side] or piles[side + 2] else piles[side]

    /** Parts of the score of a side: most cards, most chillak, 2 chillak, 10 g'isht, cleaned tables. */
    fun parts(side: Int): IntArray {
        val sides = rules.sides
        fun most(k: Int, f: (Int) -> Int): Int {
            val all = List(sides, f)
            val best = all.max()
            val same = all.count { it == best }
            return if (all[side] != best) 0 else if (same == 1) k else if (same == 2) k / 2 else 0
        }
        val m = pile(side)
        val sweeps = if (rules.variant and CLEAN != 0) cleans[side] + (if (rules.teams) cleans[side + 2] else 0) else 0
        return intArrayOf(
            most(2) { Pack.count(pile(it)) }, most(1) { Pack.count(Pack.ofSuit(pile(it), Pack.CHILLAK)) },
            if (Pack.has(m, TWO)) 1 else 0, if (Pack.has(m, TEN)) 1 else 0, sweeps,
        )
    }

    override fun look(viewer: Int): Board = Board(
        Kind.PIRRA, n, rules.teams, rules.variant, hands[viewer], List(n) { Pack.count(hands[(viewer + it) % n]) }, table.indices.map { Spot(table[it], slots[it]) },
        left, -1, List(n) { Pack.count(piles[(viewer + it) % n]) }, 0, (turn - viewer + n) % n, over, -1,
        List(n) { cleans[(viewer + it) % n] } + (if (lastTaker < 0) -1 else (lastTaker - viewer + n) % n) +
            (if (over) (0 until rules.sides).flatMap { parts((rules.side(viewer) + it) % rules.sides).toList() } else emptyList()), if (turn == viewer) moves() else emptyList(),
    )

    override fun copy(): Pirra = Pirra(rules).also { o ->
        o.base(this)
        o.table.addAll(table)
        o.slots.addAll(slots)
        for (i in 0 until 4) {
            o.piles[i] = piles[i]
            o.cleans[i] = cleans[i]
        }
        o.lastTaker = lastTaker
        o.first = first
    }

    override fun guess(viewer: Int, rnd: Random): Deal = copy().also { it.redeal(viewer, unknown(viewer, lying() or piles.fold(0L) { a, b -> a or b }), rnd) }

    private fun price(m: Long): Double {
        var v = 0.0
        Pack.each(m) { c -> v += 1.0 + (if (Pack.suit(c) == Pack.CHILLAK) 1.2 else 0.0) + if (c == TWO || c == TEN) 9.0 else 0.0 }
        return v
    }

    override fun quick(rnd: Random): Move {
        val t = lying()
        var best: Move? = null
        var bestV = -1e9
        for (m in moves()) {
            var v = rnd.nextDouble() * 0.6
            if (m.type == TAKE) {
                v += 10 + price(m.mask)
                if (m.mask and hands[turn].inv() == t && rules.variant and CLEAN != 0) v += 9
            } else {
                v -= price(m.mask)
                // another card that can take it back next time
                val c = java.lang.Long.numberOfTrailingZeros(m.mask)
                if (Pack.of(hands[turn] and m.mask.inv(), Pack.value(c)) != 0L) v += 1.5
                if (Pack.value(c) in Pack.JACK..Pack.KING) v += 0.7
            }
            if (v > bestV) {
                bestV = v
                best = m
            }
        }
        return best ?: moves()[0]
    }

    override fun gain(side: Int) = parts(side).sum()
    override fun points(side: Int) = Pack.count(pile(side))

    override fun worth(seat: Int): Double {
        val s = rules.side(seat)
        val others = (0 until rules.sides).filter { it != s }
        return (gain(s) - others.map { gain(it) }.average()) * 3.0 + (points(s) - others.map { points(it) }.average()) * 0.06
    }

    companion object {
        const val LAY = 0
        const val TAKE = 1

        /** Every cleaned table gives a point. */
        const val CLEAN = 1

        /** To 11 instead of 21. */
        const val SHORT = 2
        val TWO = Pack.card(Pack.CHILLAK, 2)
        val TEN = Pack.card(Pack.GISHT, 10)

        private fun worth(c: Int) = if (Pack.value(c) == Pack.ACE) 1 else Pack.value(c)

        /** Every set of table cards the card may take. */
        fun captures(card: Int, table: Long): List<Long> {
            val v = Pack.value(card)
            if (v in Pack.JACK..Pack.KING) return Pack.list(Pack.of(table, v)).map { Pack.bit(it) }
            val t = Pack.list(table).filter { Pack.value(it) !in Pack.JACK..Pack.KING }
            val out = ArrayList<Long>()
            fun look(i: Int, left: Int, m: Long) {
                if (left == 0) {
                    out.add(m)
                    return
                }
                for (k in i until t.size) if (worth(t[k]) <= left) look(k + 1, left - worth(t[k]), m or Pack.bit(t[k]))
            }
            look(0, worth(card), 0L)
            return out
        }
    }
}
