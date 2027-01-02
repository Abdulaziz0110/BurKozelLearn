package uz.burkozel.games

import uz.burkozel.engine.Move
import java.util.Random

enum class Kind { BURKOZEL, DURAK, O108, PIRRA, ISHON, NINE }

/** What an online table sends to a player: the picture he may see. */
interface Look {
    val n: Int
    val myTurn: Boolean
    val over: Boolean
    val turn: Int
    fun allows(m: Move): Boolean
}

/** Something that happens at the table and is shown with movement. */
interface Act

/** Places a card can move between. HAND and PILE belong to a seat. */
object Place {
    const val HAND = 0
    const val PILE = 4
    const val TABLE = 8
    const val STOCK = 9
    const val HEAP = 10
    /** The open card under the stock. */
    const val OPEN = 11
}

/** One card on its way; card = -1 when the viewer may not see it. [slot] and [layer] are its place on the table. */
data class Shift(val card: Int, val from: Int, val to: Int, val slot: Int = 0, val layer: Int = 0)

/** Movements that happen together, and a word said at the same time ([note], see [Say]) by [seat]. */
data class Flow(val shifts: List<Shift>, val note: Int = 0, val seat: Int = 0, val arg: Int = 0) : Act

object Say {
    const val NOTHING = 0
    const val PASS = 1
    const val TAKE = 2
    const val BEATEN = 3
    const val SUIT = 4
    const val SKIP = 5
    const val CLAIM = 6
    const val LIAR = 7
    const val HONEST = 8
    const val DOUBT = 9
    const val FOUR = 10
    const val CLEAN = 11
    const val OUT = 12
    const val DEAL = 13
    const val PUSH = 14
    const val SHUFFLE = 15
}

/** A card lying on the table. */
data class Spot(val card: Int, val slot: Int, val layer: Int = 0)

/**
 * The table as one player sees it; he is always seat 0. [info] means something else in every game, see the game itself.
 * [moves] is everything the viewer may do now (empty when it is not his turn).
 */
data class Board(
    val kind: Kind,
    override val n: Int,
    val teams: Boolean,
    val variant: Int,
    val hand: Long,
    val counts: List<Int>,
    val table: List<Spot>,
    val stock: Int,
    val open: Int,
    val piles: List<Int>,
    val heap: Int,
    override val turn: Int,
    override val over: Boolean,
    /** Trump or the ordered suit, -1 when there is none. */
    val sign: Int,
    val info: List<Int>,
    val moves: List<Move>,
) : Look {
    override val myTurn: Boolean get() = turn == 0 && !over

    override fun allows(m: Move): Boolean = myTurn && (m in moves || kind == Kind.ISHON && Ishon.mayPut(this, m))
}

/** Which game is played and how: [variant] is a set of bits that means something else in every game. */
data class Rules(val kind: Kind, val n: Int, val teams: Boolean = false, val variant: Int = 0) {
    val sides: Int get() = if (teams) 2 else n
    val pack: Int get() = if (kind == Kind.PIRRA) 52 else 36

    /** Points are good in Pirra; everywhere else they are penalties. */
    val good: Boolean get() = kind == Kind.PIRRA

    /** The game ends when a side has collected this. */
    val limit: Int
        get() = when (kind) {
            Kind.BURKOZEL -> 12
            Kind.DURAK, Kind.ISHON -> 3
            Kind.O108 -> 108
            Kind.PIRRA -> if (variant and Pirra.SHORT != 0) 11 else 21
            Kind.NINE -> 30
        }

    fun side(seat: Int): Int = if (teams) seat % 2 else seat

    fun deal(deck: IntArray, first: Int): Deal = when (kind) {
        Kind.BURKOZEL -> Goat(this).also { it.start(deck, first) }
        Kind.DURAK -> Durak(this).also { it.start(deck) }
        Kind.O108 -> O108(this).also { it.start(deck, first) }
        Kind.PIRRA -> Pirra(this).also { it.start(deck, first) }
        Kind.ISHON -> Ishon(this).also { it.start(deck, first) }
        Kind.NINE -> Nine(this).also { it.start(deck) }
    }

    /** Adds a finished round to the score of the game. */
    fun add(totals: IntArray, d: Deal) {
        for (i in 0 until sides) {
            totals[i] += d.gain(i)
            // exactly 108 burns everything
            if (kind == Kind.O108 && totals[i] == 108) totals[i] = 0
        }
    }

    fun finished(totals: IntArray): Boolean {
        val t = totals.take(sides)
        return when (kind) {
            Kind.O108 -> t.any { it > 108 }
            Kind.PIRRA -> t.any { it >= limit } && t.count { it == t.max() } == 1
            else -> t.any { it >= limit }
        }
    }

    /** The side that has lost a finished game. */
    fun loser(totals: IntArray): Int = (0 until sides).maxByOrNull { if (good) -totals[it] else totals[it] } ?: 0
    fun winner(totals: IntArray): Int = (0 until sides).minByOrNull { if (good) -totals[it] else totals[it] } ?: 0
}

/** One round of any game: the rules, what everybody sees, and what a thinking player needs. */
abstract class Deal(val rules: Rules) {
    val n = rules.n
    abstract val turn: Int
    abstract val over: Boolean

    /** Everything the player to move may do; a sensible part of it when the whole would be too much. */
    abstract fun moves(): List<Move>
    open fun legal(m: Move): Boolean = m in moves()

    /** Makes a legal move and returns what each player sees. */
    abstract fun play(m: Move): List<List<Act>>

    /** The same without the pictures, for thinking. */
    abstract fun apply(m: Move)
    abstract fun opening(): List<List<Act>>
    abstract fun look(viewer: Int): Look
    abstract fun copy(): Deal

    /** The same table with the cards [viewer] can not know dealt again. */
    abstract fun guess(viewer: Int, rnd: Random): Deal

    /** A quick reasonable move that uses only what the player himself sees. */
    abstract fun quick(rnd: Random): Move

    /** What the round adds to the score of a side. */
    abstract fun gain(side: Int): Int

    /** Points to be shown after the round. */
    open fun points(side: Int): Int = gain(side)

    /** How good the end of the round is for a player; 10 is about one lost or won round. */
    abstract fun worth(seat: Int): Double

    /** Player who has declared Bura, for the old game only. */
    open val bura: Int get() = -1
}

/** Common part of the five new games: hands, a stock and the record of movements. */
abstract class Plain(rules: Rules) : Deal(rules) {
    val hands = LongArray(4)
    var stock = IntArray(0)
    var at = 0
    final override var turn = 0
    final override var over = false

    /** Cards everybody knows are in that hand. */
    val known = LongArray(4)

    /** Cards everybody knows are NOT in that hand: he has passed when one of them would have helped. */
    val lacks = LongArray(4)
    val full get() = Pack.all(rules.pack)
    val left get() = stock.size - at

    /** Null while nobody is watching. */
    private var film: ArrayList<Scene>? = null

    private class Moving(val card: Int, val from: Int, val to: Int, val slot: Int, val layer: Int, val seen: Int)
    private class Scene(val note: Int, val seat: Int, val arg: Int) {
        val list = ArrayList<Moving>()
    }

    protected fun scene(note: Int = Say.NOTHING, seat: Int = 0, arg: Int = 0) {
        film?.add(Scene(note, seat, arg))
    }

    /** [seen] = bits of the seats that see the face on the way. */
    protected fun move(card: Int, from: Int, to: Int, slot: Int = 0, layer: Int = 0, seen: Int = EVERYBODY) {
        val f = film ?: return
        if (f.isEmpty()) f.add(Scene(Say.NOTHING, 0, 0))
        f.last().list.add(Moving(card, from, to, slot, layer, seen))
    }

    final override fun play(m: Move): List<List<Act>> {
        film = ArrayList()
        apply(m)
        return develop()
    }

    private fun develop(): List<List<Act>> {
        val f = film.orEmpty()
        film = null
        fun turned(place: Int, v: Int) = when (place) {
            in 0..3 -> (place - v + n) % n
            in 4..7 -> 4 + (place - 4 - v + n) % n
            else -> place
        }
        return List(n) { v ->
            f.map { s ->
                Flow(s.list.map { Shift(if (it.seen shr v and 1 == 1) it.card else -1, turned(it.from, v), turned(it.to, v), it.slot, it.layer) }, s.note, (s.seat - v + n) % n, s.arg)
            }
        }
    }

    /** How the cards have been dealt: everything from the stock, which has [Flow.arg] cards at first. */
    final override fun opening(): List<List<Act>> = develop()

    protected fun deck(d: IntArray, each: Int) {
        var k = 0
        film = ArrayList()
        scene(Say.DEAL, 0, d.size)
        for (i in 0 until each) for (p in 0 until n) {
            move(d[k], Place.STOCK, Place.HAND + p, seen = 1 shl p)
            hands[p] = hands[p] or Pack.bit(d[k++])
        }
        stock = d.copyOfRange(k, d.size)
        at = 0
    }

    protected fun take(p: Int): Int {
        val c = stock[at++]
        hands[p] = hands[p] or Pack.bit(c)
        lacks[p] = 0L
        return c
    }

    fun next(p: Int) = (p + 1) % n

    protected fun base(o: Plain) {
        for (i in 0 until 4) {
            hands[i] = o.hands[i]
            known[i] = o.known[i]
            lacks[i] = o.lacks[i]
        }
        stock = o.stock.copyOf()
        at = o.at
        turn = o.turn
        over = o.over
    }

    /** Cards the viewer has not seen and can not place. [gone] = cards lying open or away. */
    fun unknown(viewer: Int, gone: Long): Long {
        var u = full and gone.inv() and hands[viewer].inv()
        for (i in 0 until n) if (i != viewer) u = u and (known[i] and hands[i]).inv()
        return u
    }

    /** Deals the unknown cards again into the other hands and the stock; the cards of [fixed] places of the stock stay. */
    protected fun redeal(viewer: Int, unknown: Long, rnd: Random, fixed: (Int) -> Boolean = { false }): IntArray {
        val pool = Pack.list(unknown).toIntArray()
        val need = IntArray(4) { if (it >= n || it == viewer) 0 else Pack.count(hands[it] and (known[it]).inv()) }
        val sizes = IntArray(4) { need[it] }
        var best: LongArray? = null
        var bestBad = Int.MAX_VALUE
        var rest = IntArray(0)
        for (turnNo in 0 until 25) {
            shuffle(pool, rnd)
            var q = 0
            val h = LongArray(4)
            var bad = 0
            for (i in 0 until n) if (i != viewer) {
                for (k in 0 until sizes[i]) if (q < pool.size) h[i] = h[i] or Pack.bit(pool[q++])
                bad += Pack.count(h[i] and lacks[i])
            }
            if (bad < bestBad) {
                bestBad = bad
                best = h
                rest = pool.copyOfRange(q, pool.size)
            }
            if (bad == 0) break
        }
        val h = best ?: LongArray(4)
        for (i in 0 until n) if (i != viewer) hands[i] = h[i] or (hands[i] and known[i])
        var q = 0
        for (pos in at until stock.size) if (!fixed(pos) && q < rest.size) stock[pos] = rest[q++]
        return rest.copyOfRange(q, rest.size)
    }

    companion object {
        const val EVERYBODY = 15

        fun shuffle(a: IntArray, rnd: Random) {
            for (i in a.size - 1 downTo 1) {
                val j = rnd.nextInt(i + 1)
                a[i] = a[j].also { a[j] = a[i] }
            }
        }
    }
}
