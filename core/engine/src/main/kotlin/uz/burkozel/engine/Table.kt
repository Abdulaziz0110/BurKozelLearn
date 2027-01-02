package uz.burkozel.engine

import uz.burkozel.games.Act
import uz.burkozel.games.Look

/**
 * The table as one player sees it. Seats are turned so that the viewer is always seat 0; nothing he may not know is inside.
 * Used by the screen for every kind of game and sent to the guest in an online game.
 */
data class TableView(
    override val n: Int,
    val teams: Boolean,
    val handSize: Int,
    /** Cards of the viewer. */
    val hand: Long,
    val counts: List<Int>,
    /** Cards of each seat in the current (or last) trick; 0 when they are face down and not the viewer's. */
    val played: List<Long>,
    val playedCount: List<Int>,
    val up: List<Boolean>,
    val trickActive: Boolean,
    val leader: Int,
    override val turn: Int,
    val best: Int,
    val bestMask: Long,
    val k: Int,
    val winner: Int,
    val trickNo: Int,
    override val over: Boolean,
    val trump: Int,
    /** Open trump card under the stock, -1 when it has been drawn. */
    val openCard: Int,
    val stockLeft: Int,
    /** Last card of the stock after somebody has shown it, else -1. */
    val hiddenCard: Int,
    val hiddenTo: Int,
    /** Number of cards in the pile of each seat. */
    val piles: List<Int>,
    val maxLead: Int,
    val buraPlayer: Int,
) : Look {
    override val myTurn: Boolean get() = turn == 0 && !over

    // The same conditions as in Round, from what the viewer knows himself.
    fun canLead(m: Long): Boolean {
        if (!myTurn || trickActive || m == 0L || m and hand.inv() != 0L || Cards.count(m) > maxLead) return false
        return m and Cards.suitMask(Cards.suit(Cards.lowest(m))).inv() == 0L
    }

    fun canAnswer(m: Long, faceUp: Boolean): Boolean {
        if (!myTurn || !trickActive || m and hand.inv() != 0L || Cards.count(m) != k) return false
        return if (faceUp) Cards.beats(m, bestMask, trump) else mayThrow()
    }

    fun canBeat(): Boolean = trickActive && Ai.cheapestBeat(hand, bestMask, trump) != 0L

    /** True when the viewer may answer face down; otherwise he has to beat. */
    fun mayThrow(): Boolean = trickActive && (teams && best % 2 == 0 || Ai.cheapestBeat(hand, bestMask, trump) == 0L)

    fun canSwap(): Boolean = myTurn && !trickActive && openCard >= 0 && Cards.rank(openCard) == Cards.ACE &&
        Cards.has(hand, Cards.card(Cards.suit(openCard), Cards.SIX))

    fun canBura(): Boolean = myTurn && !trickActive && Cards.count(hand and Cards.suitMask(trump)) >= 4

    override fun allows(m: Move): Boolean = when (m.type) {
        Move.LEAD -> canLead(m.mask)
        Move.UP -> canAnswer(m.mask, true)
        Move.DOWN -> canAnswer(m.mask, false)
        Move.SWAP -> canSwap()
        else -> canBura()
    }

    companion object {
        fun of(r: Round, viewer: Int): TableView {
            val n = r.n
            fun seat(i: Int) = (viewer + i) % n
            fun turned(p: Int) = if (p < 0) -1 else (p - viewer + n) % n
            val shown = r.trickActive || r.lastWinner >= 0
            return TableView(
                n = n,
                teams = r.teams,
                handSize = r.handSize,
                hand = r.hand[viewer],
                counts = List(n) { Cards.count(r.hand[seat(it)]) },
                played = List(n) { val p = seat(it); if (shown && (r.up[p] || p == viewer)) r.played[p] else 0L },
                playedCount = List(n) { if (shown) Cards.count(r.played[seat(it)]) else 0 },
                up = List(n) { r.up[seat(it)] },
                trickActive = r.trickActive,
                leader = turned(r.leader),
                turn = turned(r.turn),
                best = turned(r.best),
                bestMask = if (r.trickActive) r.bestMask else 0L,
                k = r.k,
                winner = if (!r.trickActive && shown) turned(r.lastWinner) else -1,
                trickNo = r.trickNo,
                over = r.over,
                trump = r.trump,
                openCard = if (r.trumpInStock()) r.stock[r.stockLen - 2] else -1,
                stockLeft = r.stockLeft(),
                hiddenCard = if (r.hDrawn) r.hCard else -1,
                hiddenTo = turned(r.trumpChanger),
                piles = List(n) { Cards.count(r.taken[seat(it)]) },
                maxLead = r.maxLead(),
                buraPlayer = turned(r.buraPlayer),
            )
        }
    }
}

/**
 * One visible thing that happened at the table, for showing it with movement.
 * [player] is a seat, [cards] the faces the viewer may see (0 when he may not), [count] the number of cards.
 */
data class Ev(val type: Int, val player: Int, val cards: Long = 0L, val count: Int = 0, val card: Int = -1) : Act {
    companion object {
        /** Hands have been dealt; cards = the viewer's hand, card = open trump card, count = cards in the stock. */
        const val DEAL = 0
        const val LEAD = 1
        const val UP = 2
        const val DOWN = 3
        /** The winner takes everything on the table. */
        const val TAKE = 4
        /** One card is drawn; card = its face if the viewer may see it. */
        const val DRAW = 5
        /** The player draws the open trump card. */
        const val DRAW_OPEN = 6
        /** The player draws the hidden last card and shows it: its suit is the trump from now on. */
        const val DRAW_LAST = 7
        /** The six is exchanged for the open ace (card). */
        const val SWAP = 8
        const val BURA = 9
        /** The last cards of the only player who still has some go to his pile. */
        const val REST = 10
    }
}

/** Turns a move into events. The rules themselves stay in [Round]. */
object Events {
    /** Beginning of a round for one viewer. */
    fun deal(r: Round, viewer: Int): Ev = Ev(Ev.DEAL, 0, r.hand[viewer], r.stockLeft(), r.trumpCard)

    /** Applies the legal move to [r] and returns what each player sees, index = viewer. */
    fun apply(r: Round, m: Move): List<List<Ev>> {
        val n = r.n
        val p = r.turn
        val before = r.copy()
        val open = if (r.trumpInStock()) r.stock[r.stockLen - 2] else -1
        Ai.apply(r, p, m)
        val all = List(n) { ArrayList<Ev>() }
        fun turned(viewer: Int, who: Int) = (who - viewer + n) % n
        fun say(type: Int, who: Int, cards: Long = 0L, count: Int = Cards.count(cards), card: Int = -1, secret: Boolean = false) {
            for (v in 0 until n) {
                val hide = secret && v != who
                all[v].add(Ev(type, turned(v, who), if (hide) 0L else cards, count, if (hide) -1 else card))
            }
        }
        when (m.type) {
            Move.SWAP -> {
                say(Ev.SWAP, p, card = open)
                return all
            }
            Move.BURA -> {
                say(Ev.BURA, p, before.hand[p])
                return all
            }
            Move.LEAD -> say(Ev.LEAD, p, m.mask)
            Move.UP -> say(Ev.UP, p, m.mask)
            else -> say(Ev.DOWN, p, m.mask, secret = true)
        }
        if (r.trickNo == before.trickNo) return all
        val w = r.lastWinner
        say(Ev.TAKE, w, count = (0 until n).sumOf { Cards.count(r.played[it]) })
        // who got which card of the stock
        val rest = LongArray(n) { before.hand[it] and (if (it == p) m.mask.inv() else -1L) }
        for (pos in before.stockPos until r.stockPos) {
            val c = r.stock[pos]
            val who = (0 until n).firstOrNull { Cards.has(r.hand[it], c) || (r.over && Cards.has(r.taken[it], c)) } ?: continue
            rest[who] = rest[who] or Cards.bit(c)
            when (pos) {
                r.stockLen - 1 -> say(Ev.DRAW_LAST, who, Cards.bit(c), 1, c)
                r.stockLen - 2 -> say(Ev.DRAW_OPEN, who, Cards.bit(c), 1, c)
                else -> say(Ev.DRAW, who, Cards.bit(c), 1, c, secret = true)
            }
        }
        if (r.over) {
            for (i in 0 until n) if (rest[i] != 0L) say(Ev.REST, i, rest[i])
        }
        return all
    }
}
