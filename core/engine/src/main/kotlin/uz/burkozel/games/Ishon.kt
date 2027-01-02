package uz.burkozel.games

import uz.burkozel.engine.Move
import java.util.Random

/**
 * Ishonmayman: cards are laid face down and named, the name may be a lie. The next one lays more of the same name or says "ishonmayman":
 * the last cards are opened and the one who was wrong takes the whole pile. Four of a kind leave the game at once.
 *
 * Board.info = named value (0 = nobody has begun), number of the last cards, who laid them, values that have left the game (bits).
 */
class Ishon(rules: Rules) : Plain(rules) {
    private var claim = 0
    private val pile = ArrayList<Int>()
    /** Who laid the card, parallel to [pile]. */
    private val by = ArrayList<Int>()
    private var lastCount = 0
    private var lastSeat = -1
    private var gone = 0L
    private var winner = -1
    private var steps = 0

    fun start(d: IntArray, first: Int) {
        deck(d, 36 / n)
        turn = first % n
        for (p in 0 until n) fours(p)
    }

    /** Four of a kind go away face up. */
    private fun fours(p: Int) {
        for (v in 6..14) {
            val g = Pack.of(hands[p], v)
            if (Pack.count(g) < 4) continue
            scene(Say.FOUR, p, v)
            Pack.each(g) { move(it, Place.HAND + p, Place.HEAP) }
            hands[p] = hands[p] and g.inv()
            known[p] = known[p] and g.inv()
            gone = gone or g
        }
        if (hands[p] == 0L && !over) {
            winner = p
            over = true
        }
    }

    private fun left(v: Int) = Pack.of(gone, v) == 0L
    private fun lastOut() = lastSeat >= 0 && hands[lastSeat] == 0L

    private fun groups(h: Long, v: Int): List<Long> {
        val g = Pack.list(Pack.of(h, v))
        return (1..g.size).map { k -> g.take(k).fold(0L) { a, c -> a or Pack.bit(c) } }
    }

    /** The moves worth thinking about: every honest one and cheap lies with one or two cards. */
    override fun moves(): List<Move> {
        val out = ArrayList<Move>()
        if (over) return out
        val h = hands[turn]
        if (claim > 0) out.add(Move(CALL, 0L))
        if (claim > 0 && lastOut()) {
            out.add(Move(BELIEVE, 0L))
            return out
        }
        val names = if (claim > 0) listOf(claim) else (6..14).filter { left(it) }
        for (v in names) {
            for (g in groups(h, v)) out.add(Move(PUT, g, v))
            if (claim > 0 || Pack.of(h, v) != 0L) {
                val junk = Pack.list(h and Pack.of(h, v).inv()).sortedBy { Pack.count(Pack.of(h, Pack.value(it))) }
                if (junk.isNotEmpty()) out.add(Move(PUT, Pack.bit(junk[0]), v))
                if (junk.size > 1) out.add(Move(PUT, Pack.bit(junk[0]) or Pack.bit(junk[1]), v))
                val own = Pack.of(h, v)
                if (own != 0L && junk.isNotEmpty() && Pack.count(own) < 4) out.add(Move(PUT, own or Pack.bit(junk[0]), v))
            }
        }
        return out.distinct()
    }

    override fun legal(m: Move): Boolean = when {
        over -> false
        m.type == CALL -> claim > 0
        m.type == BELIEVE -> claim > 0 && lastOut()
        else -> !(claim > 0 && lastOut()) && m.mask != 0L && m.mask and hands[turn].inv() == 0L && Pack.count(m.mask) <= 4 &&
            m.arg in 6..14 && (if (claim > 0) m.arg == claim else left(m.arg))
    }

    override fun apply(m: Move) {
        val p = turn
        if (++steps > MOST) {
            winner = (0 until n).minByOrNull { Pack.count(hands[it]) } ?: 0
            over = true
            return
        }
        when (m.type) {
            PUT -> {
                claim = m.arg
                lastCount = Pack.count(m.mask)
                lastSeat = p
                scene(Say.CLAIM, p, claim * 10 + lastCount)
                Pack.each(m.mask) {
                    move(it, Place.HAND + p, Place.TABLE, 0, pile.size, 1 shl p)
                    pile.add(it)
                    by.add(p)
                }
                hands[p] = hands[p] and m.mask.inv()
                known[p] = known[p] and m.mask.inv()
                turn = next(p)
            }
            BELIEVE -> {
                scene(Say.HONEST, lastSeat)
                winner = lastSeat
                over = true
            }
            else -> call(p)
        }
    }

    private fun call(p: Int) {
        val from = pile.size - lastCount
        val shown = (from until pile.size).map { pile[it] }
        val liar = shown.any { Pack.value(it) != claim }
        scene(Say.DOUBT, p)
        for ((i, c) in shown.withIndex()) move(c, Place.TABLE, Place.TABLE, 1, from + i)
        val who = if (liar) lastSeat else p
        scene(if (liar) Say.LIAR else Say.HONEST, lastSeat)
        for ((i, c) in pile.withIndex()) {
            hands[who] = hands[who] or Pack.bit(c)
            move(c, Place.TABLE, Place.HAND + who, seen = if (i >= from) EVERYBODY else 1 shl who)
        }
        for (c in shown) known[who] = known[who] or Pack.bit(c)
        pile.clear()
        by.clear()
        claim = 0
        lastCount = 0
        val other = lastSeat
        lastSeat = -1
        if (!liar && hands[other] == 0L) {
            winner = other
            over = true
            return
        }
        turn = if (liar) p else other
        fours(who)
    }

    override fun look(viewer: Int): Board = Board(
        Kind.ISHON, n, false, 0, hands[viewer], List(n) { Pack.count(hands[(viewer + it) % n]) }, pile.indices.map { Spot(-1, 0, it) }, 0, -1, List(n) { 0 }, Pack.count(gone),
        (turn - viewer + n) % n, over, -1,
        listOf(claim, lastCount, if (lastSeat < 0) -1 else (lastSeat - viewer + n) % n, (6..14).filter { !left(it) }.fold(0) { a, v -> a or (1 shl v) }),
        if (turn == viewer) moves().filter { it.type != PUT } else emptyList(),
    )

    override fun copy(): Ishon = Ishon(rules).also { o ->
        o.base(this)
        o.claim = claim
        o.pile.addAll(pile)
        o.by.addAll(by)
        o.lastCount = lastCount
        o.lastSeat = lastSeat
        o.gone = gone
        o.winner = winner
        o.steps = steps
    }

    override fun guess(viewer: Int, rnd: Random): Deal = copy().also { o ->
        var mine = 0L
        for (i in pile.indices) if (by[i] == viewer) mine = mine or Pack.bit(pile[i])
        val u = unknown(viewer, gone or mine)
        val rest = o.redeal(viewer, u, rnd).toMutableList()
        for (i in pile.indices) if (by[i] != viewer && rest.isNotEmpty()) o.pile[i] = rest.removeAt(rest.size - 1)
        // people tell the truth more often than chance: sometimes the last cards are changed for honest ones
        if (claim > 0 && lastSeat != viewer && rnd.nextInt(100) < 50) for (k in pile.size - lastCount until pile.size) {
            if (Pack.value(o.pile[k]) == claim) continue
            val spare = (0 until n).firstOrNull { it != viewer && Pack.of(o.hands[it] and o.known[it].inv(), claim) != 0L } ?: continue
            val c = Pack.list(Pack.of(o.hands[spare] and o.known[spare].inv(), claim))[0]
            o.hands[spare] = o.hands[spare] and Pack.bit(c).inv() or Pack.bit(o.pile[k])
            o.pile[k] = c
        }
    }

    /** Chance that the last cards are not what has been said, seen by the player to move. */
    fun doubt(): Double {
        val mine = Pack.count(Pack.of(hands[turn], claim)) + (pile.indices).count { by[it] == turn && Pack.value(pile[it]) == claim }
        val shown = (0 until n).filter { it != turn }.sumOf { Pack.count(Pack.of(known[it] and hands[it], claim)) }
        if (mine + shown + lastCount > 4) return 1.0
        val others = pile.indices.count { by[it] != turn && it < pile.size - lastCount }
        return (0.16 + mine * 0.17 + shown * 0.17 + (lastCount - 1) * 0.12 + others * 0.05).coerceAtMost(0.93)
    }

    override fun quick(rnd: Random): Move {
        val h = hands[turn]
        if (claim > 0) {
            val d = doubt()
            if (lastOut()) return if (d > 0.1) Move(CALL, 0L) else Move(BELIEVE, 0L)
            if (d >= 1.0 || rnd.nextDouble() < d * d * (if (pile.size > 6) 0.75 else 1.0)) return Move(CALL, 0L)
            val own = Pack.of(h, claim)
            if (own != 0L) return Move(PUT, own, claim)
            if (rnd.nextDouble() < d * 0.6) return Move(CALL, 0L)
            return Move(PUT, Pack.bit(lonely(h, rnd)), claim)
        }
        val names = (6..14).filter { left(it) && Pack.of(h, it) != 0L }
        val v = names.maxByOrNull { Pack.count(Pack.of(h, it)) * 10 + rnd.nextInt(8) }
        if (v == null) return Move(PUT, Pack.bit(lonely(h, rnd)), (6..14).first { left(it) })
        var m = Pack.of(h, v)
        if (Pack.count(m) < 3 && Pack.count(h) > Pack.count(m) + 1 && rnd.nextInt(4) == 0) m = m or Pack.bit(lonely(h and m.inv(), rnd))
        return Move(PUT, m, v)
    }

    private fun lonely(h: Long, rnd: Random) = Pack.list(h).minByOrNull { Pack.count(Pack.of(h, Pack.value(it))) * 10 + rnd.nextInt(9) } ?: 0

    override fun gain(side: Int): Int {
        val most = (0 until n).maxOf { Pack.count(hands[it]) }
        return if (side != winner && Pack.count(hands[side]) == most) 1 else 0
    }

    override fun points(side: Int) = Pack.count(hands[side])
    override fun worth(seat: Int): Double {
        if (seat == winner) return 10.0
        val others = (0 until n).filter { it != seat }.map { Pack.count(hands[it]) }.average()
        return -6.0 + (others - Pack.count(hands[seat])) * 0.25
    }

    companion object {
        const val PUT = 0
        const val CALL = 1
        const val BELIEVE = 2
        private const val MOST = 400

        internal fun mayPut(b: Board, m: Move): Boolean {
            val (claim, _, _, away) = b.info
            val waiting = b.moves.any { it.type == BELIEVE }
            return m.type == PUT && !waiting && m.mask != 0L && m.mask and b.hand.inv() == 0L && Pack.count(m.mask) <= 4 && m.arg in 6..14 &&
                (if (claim > 0) m.arg == claim else away shr m.arg and 1 == 0)
        }
    }
}
