package uz.burkozel.games

import uz.burkozel.engine.Move
import java.util.Random

/**
 * Durak: 36 cards, six in a hand. The attacker and the others throw cards of the same value, the defender beats or takes everything.
 * With [PUSH] the defender may send the attack on with a card of the same value. Who stays with cards has lost.
 *
 * Board.info = attacker, defender, 1 when the defender is taking, how many cards may still be thrown.
 */
class Durak(rules: Rules) : Plain(rules) {
    private var trumpCard = -1
    var trump = 0
        private set
    private val att = IntArray(6) { -1 }
    private val def = IntArray(6) { -1 }
    private var cnt = 0
    private var attacker = 0
    private var defender = 1
    private var taking = false
    private val passed = BooleanArray(4)
    private var limit = 6
    private var heap = 0L
    /** Who is left with cards; -1 = nobody (a draw). */
    var loser = -1
        private set
    private val outAt = IntArray(4) { 99 }
    private var outs = 0

    fun start(d: IntArray) {
        deck(d, 6)
        trumpCard = stock.last()
        trump = Pack.suit(trumpCard)
        move(trumpCard, Place.STOCK, Place.OPEN)
        // the smallest trump begins
        attacker = (0 until n).minByOrNull { p -> Pack.list(Pack.ofSuit(hands[p], trump)).minOfOrNull { Pack.value(it) } ?: 99 } ?: 0
        bout(attacker)
    }

    private fun alive(p: Int) = hands[p] != 0L
    private fun after(p: Int): Int {
        var q = next(p)
        while (q != p && !alive(q)) q = next(q)
        return q
    }

    private fun bout(first: Int) {
        attacker = if (alive(first)) first else after(first)
        defender = after(attacker)
        cnt = 0
        att.fill(-1)
        def.fill(-1)
        taking = false
        passed.fill(false)
        limit = minOf(6, Pack.count(hands[defender]))
        turn = attacker
    }

    private fun open() = (0 until cnt).count { def[it] < 0 }
    private fun room() = minOf(limit - cnt, Pack.count(hands[defender]) - open())

    private fun values(): Int {
        var v = 0
        for (i in 0 until cnt) {
            v = v or (1 shl Pack.value(att[i]))
            if (def[i] >= 0) v = v or (1 shl Pack.value(def[i]))
        }
        return v
    }

    private fun fits(p: Int): Long {
        val v = values()
        var m = 0L
        Pack.each(hands[p]) { if (v shr Pack.value(it) and 1 == 1) m = m or Pack.bit(it) }
        return m
    }

    private fun beats(d: Int, a: Int) = if (Pack.suit(d) == Pack.suit(a)) Pack.value(d) > Pack.value(a) else Pack.suit(d) == trump

    private fun mayPush(c: Int): Boolean {
        if (rules.variant and PUSH == 0 || taking || cnt == 0 || cnt >= 6 || (0 until cnt).any { def[it] >= 0 }) return false
        if (Pack.value(c) != Pack.value(att[0])) return false
        val q = after(defender)
        return q != defender && Pack.count(hands[q]) >= cnt + 1
    }

    /** Groups of cards of one value inside [m], up to [most] cards. */
    private fun groups(m: Long, most: Int, out: ArrayList<Move>) {
        for (v in 6..14) {
            val g = Pack.list(Pack.of(m, v))
            for (s in 1 until (1 shl g.size)) {
                if (Integer.bitCount(s) > most) continue
                var x = 0L
                for (i in g.indices) if (s shr i and 1 == 1) x = x or Pack.bit(g[i])
                out.add(Move(PUT, x))
            }
        }
    }

    override fun moves(): List<Move> {
        val out = ArrayList<Move>()
        if (over) return out
        if (turn == defender) {
            for (i in 0 until cnt) if (def[i] < 0) Pack.each(hands[defender]) { if (beats(it, att[i])) out.add(Move(BEAT, Pack.bit(it), i)) }
            Pack.each(hands[defender]) { if (mayPush(it)) out.add(Move(SEND, Pack.bit(it))) }
            out.add(Move(TAKE, 0L))
            return out
        }
        if (cnt == 0) groups(hands[turn], limit, out) else {
            groups(fits(turn), room(), out)
            out.add(Move(PASS, 0L))
        }
        return out
    }

    override fun apply(m: Move) {
        val p = turn
        when (m.type) {
            PUT -> {
                scene()
                Pack.each(m.mask) { att[cnt] = it; leave(p, it, cnt, 0); cnt++ }
                passed.fill(false)
                if (taking) ask() else turn = defender
            }
            PASS -> {
                scene(Say.PASS, p)
                passed[p] = true
                ask()
            }
            BEAT -> {
                scene()
                val c = java.lang.Long.numberOfTrailingZeros(m.mask)
                def[m.arg] = c
                leave(p, c, m.arg, 1)
                if (open() == 0) ask()
            }
            TAKE -> {
                scene(Say.TAKE, p)
                taking = true
                passed.fill(false)
                ask()
            }
            else -> {
                scene(Say.PUSH, p)
                val c = java.lang.Long.numberOfTrailingZeros(m.mask)
                att[cnt] = c
                leave(p, c, cnt, 0)
                cnt++
                attacker = p
                defender = after(p)
                passed.fill(false)
                limit = minOf(6, Pack.count(hands[defender]))
                turn = defender
            }
        }
    }

    private fun leave(p: Int, c: Int, slot: Int, layer: Int) {
        hands[p] = hands[p] and Pack.bit(c).inv()
        known[p] = known[p] and Pack.bit(c).inv()
        move(c, Place.HAND + p, Place.TABLE, slot, layer)
    }

    /** The others may throw more, beginning with the attacker; when nobody wants to, the bout is over. */
    private fun ask() {
        if (room() > 0) for (i in 0 until n) {
            val q = (attacker + i) % n
            if (q != defender && !passed[q] && fits(q) != 0L) {
                turn = q
                return
            }
        }
        finish()
    }

    private fun finish() {
        val d = defender
        val first = attacker
        scene(if (taking) Say.NOTHING else Say.BEATEN, d)
        for (i in 0 until cnt) for (c in intArrayOf(att[i], def[i])) if (c >= 0) {
            if (taking) {
                hands[d] = hands[d] or Pack.bit(c)
                known[d] = known[d] or Pack.bit(c)
                move(c, Place.TABLE, Place.HAND + d)
            } else {
                heap = heap or Pack.bit(c)
                move(c, Place.TABLE, Place.HEAP)
            }
        }
        cnt = 0
        if (left > 0) scene()
        for (i in 0 until n) {
            val q = (first + i) % n
            if (q != d) fill(q)
        }
        fill(d)
        if (left == 0) for (i in 0 until n) if (hands[i] == 0L && outAt[i] == 99) {
            outAt[i] = outs
        }
        outs++
        val rest = (0 until n).filter { alive(it) }
        if (left == 0 && rest.size <= 1) {
            loser = rest.firstOrNull() ?: -1
            over = true
            att.fill(-1)
            def.fill(-1)
            return
        }
        bout(if (taking) after(d) else if (alive(d)) d else after(d))
    }

    private fun fill(p: Int) {
        while (left > 0 && Pack.count(hands[p]) < 6) {
            val last = left == 1
            val c = take(p)
            if (last) known[p] = known[p] or Pack.bit(c)
            move(c, if (last) Place.OPEN else Place.STOCK, Place.HAND + p, seen = if (last) EVERYBODY else 1 shl p)
        }
    }

    override fun look(viewer: Int): Board {
        fun turned(p: Int) = (p - viewer + n) % n
        val spots = ArrayList<Spot>()
        for (i in 0 until cnt) {
            spots.add(Spot(att[i], i, 0))
            if (def[i] >= 0) spots.add(Spot(def[i], i, 1))
        }
        return Board(
            Kind.DURAK, n, false, rules.variant, hands[viewer], List(n) { Pack.count(hands[(viewer + it) % n]) }, spots, (left - 1).coerceAtLeast(0),
            if (left > 0) trumpCard else -1, List(n) { 0 }, Pack.count(heap), turned(turn), over, trump,
            listOf(turned(attacker), turned(defender), if (taking) 1 else 0, room().coerceAtLeast(0)), if (turn == viewer) moves() else emptyList(),
        )
    }

    override fun copy(): Durak = Durak(rules).also { o ->
        o.base(this)
        o.trumpCard = trumpCard
        o.trump = trump
        for (i in 0 until 6) {
            o.att[i] = att[i]
            o.def[i] = def[i]
        }
        o.cnt = cnt
        o.attacker = attacker
        o.defender = defender
        o.taking = taking
        for (i in 0 until 4) {
            o.passed[i] = passed[i]
            o.outAt[i] = outAt[i]
        }
        o.limit = limit
        o.heap = heap
        o.loser = loser
        o.outs = outs
    }

    override fun guess(viewer: Int, rnd: Random): Deal = copy().also { o ->
        var gone = heap
        for (i in 0 until cnt) for (c in intArrayOf(att[i], def[i])) if (c >= 0) gone = gone or Pack.bit(c)
        if (left > 0) gone = gone or Pack.bit(trumpCard)
        o.redeal(viewer, unknown(viewer, gone), rnd) { it == stock.size - 1 }
    }

    /** How much a card is worth in the hand. */
    private fun keep(c: Int) = Pack.value(c) + if (Pack.suit(c) == trump) 20 else 0

    override fun quick(rnd: Random): Move {
        val h = Pack.list(hands[turn])
        val late = left < 4
        if (turn == defender) {
            var worst = 0
            var first: Move? = null
            var used = 0L
            for (i in 0 until cnt) if (def[i] < 0) {
                val c = h.filter { !Pack.has(used, it) && beats(it, att[i]) }.minByOrNull { keep(it) }
                if (c == null) {
                    worst = 99
                    break
                }
                used = used or Pack.bit(c)
                if (first == null) first = Move(BEAT, Pack.bit(c), i)
                worst = maxOf(worst, keep(c))
            }
            val send = h.filter { mayPush(it) }.minByOrNull { keep(it) }
            if (send != null && (keep(send) < 20 || worst > 27) && rnd.nextInt(5) > 0) return Move(SEND, Pack.bit(send))
            if (first == null || worst == 99) return Move(TAKE, 0L)
            if (worst > 30 && !late && cnt <= 2 && rnd.nextInt(3) > 0) return Move(TAKE, 0L)
            return first
        }
        if (cnt == 0) {
            val low = h.minByOrNull { keep(it) - if (Pack.value(it) < 13 && Pack.count(Pack.of(hands[turn], Pack.value(it))) > 1) 2 else 0 } ?: h[0]
            var m = Pack.bit(low)
            if (Pack.suit(low) != trump) for (c in h) if (c != low && Pack.value(c) == Pack.value(low) && Pack.suit(c) != trump && Pack.count(m) < limit) m = m or Pack.bit(c)
            return Move(PUT, m)
        }
        val c = Pack.list(fits(turn)).minByOrNull { keep(it) } ?: return Move(PASS, 0L)
        val fine = keep(c) <= (if (late) 14 else if (taking) 10 else 12) || late && !taking && rnd.nextInt(2) == 0
        return if (fine) Move(PUT, Pack.bit(c)) else Move(PASS, 0L)
    }

    override fun gain(side: Int) = if (side == loser) 1 else 0
    override fun points(side: Int) = Pack.count(hands[side])
    override fun worth(seat: Int): Double = when {
        loser == seat -> -10.0
        loser < 0 -> 2.0
        else -> 10.0 - outAt[seat].coerceAtMost(20) * 0.05
    }

    companion object {
        const val PUT = 0
        const val PASS = 1
        const val BEAT = 2
        const val TAKE = 3
        const val SEND = 4
        const val PUSH = 1
    }
}
