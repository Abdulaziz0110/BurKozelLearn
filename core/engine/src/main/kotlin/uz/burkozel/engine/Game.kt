package uz.burkozel.engine

import java.util.Random

/** What happened in one finished trick (or a special action), for replays and memory drills. */
class TrickLog(
    val kind: Int,
    val leader: Int,
    val played: LongArray,
    val up: BooleanArray,
    val winner: Int,
    val trumpAfter: Int,
    val hiddenCard: Int,
    val hiddenTo: Int,
) {
    companion object {
        const val TRICK = 0
        const val SWAP = 1
        const val BURA = 2
    }
}

/** A deal plus its history, with bot players of three strengths. */
class Game(val players: Int, val teams: Boolean, buriedVisible: Boolean, seed: Long) {
    val rnd = Random(seed)
    val round = Round()
    val log = ArrayList<TrickLog>()

    init {
        round.buriedVisibleToTaker = buriedVisible
    }

    fun deal(firstLeader: Int) {
        val bv = round.buriedVisibleToTaker
        round.deal(rnd, players, teams, firstLeader)
        round.buriedVisibleToTaker = bv
        log.clear()
    }

    /** The same with a known deck: for a game that is continued. */
    fun deal(deck: IntArray, firstLeader: Int) {
        round.dealFixed(deck, players, teams, firstLeader)
        log.clear()
    }

    /** Applies a legal move of the player to move and records finished tricks. Returns false if illegal. */
    fun play(m: Move): Boolean {
        val r = round
        val p = r.turn
        if (!Ai.isLegal(r, p, m)) return false
        val before = r.trickNo
        val hiddenBefore = r.hDrawn
        Ai.apply(r, p, m)
        when (m.type) {
            Move.SWAP -> log.add(TrickLog(TrickLog.SWAP, p, LongArray(4), BooleanArray(4), p, r.trump, -1, -1))
            Move.BURA -> log.add(TrickLog(TrickLog.BURA, p, LongArray(4), BooleanArray(4), p, r.trump, -1, -1))
            else -> if (r.trickNo != before) {
                val hidden = if (!hiddenBefore && r.hDrawn) r.hCard else -1
                log.add(
                    TrickLog(
                        TrickLog.TRICK, r.lastLeader, r.played.copyOf(), r.up.copyOf(), r.lastWinner, r.trump,
                        hidden, if (hidden >= 0) r.trumpChanger else -1,
                    )
                )
            }
        }
        return true
    }

    /** Move for a bot of the given strength (0 easy, 1 medium, 2 strong). */
    fun botMove(level: Int, stop: () -> Boolean = { false }): Move = chooseBotMove(round.copy(), level, rnd.nextLong(), stop)

    companion object {
        /** Thread-safe: works only on the given copy. */
        fun chooseBotMove(copy: Round, level: Int, seed: Long, stop: () -> Boolean = { false }): Move {
            val ai = Ai(Random(seed))
            if (level <= 0) return ai.heuristic(copy, copy.turn)
            val ev = if (level == 1) ai.evaluate(copy, 16, 350, stop) else ai.evaluate(copy, 48, 1100, stop)
            if (ev.moves.isEmpty()) return ai.heuristic(copy, copy.turn)
            return ev.best
        }
    }
}

/** Random game positions for drills. */
object Scenarios {
    /** Plays the heuristic for everybody for the given number of tricks, then stops at a point where it is player 0's turn. */
    fun play(rnd: Random, players: Int, teams: Boolean, tricks: Int, buriedVisible: Boolean = false): Game {
        while (true) {
            val g = Game(players, teams, buriedVisible, rnd.nextLong())
            g.deal(rnd.nextInt(players))
            val ai = Ai(Random(rnd.nextLong()))
            var guard = 0
            while (!g.round.over && guard++ < 200) {
                val r = g.round
                if (r.trickNo >= tricks && r.turn == 0) return g
                val m = ai.heuristic(r, r.turn)
                g.play(m)
            }
        }
    }

    /** A position after the stock is empty (end game) with player 0 to move. */
    fun endgame(rnd: Random, players: Int): Game {
        while (true) {
            val g = Game(players, false, false, rnd.nextLong())
            g.deal(rnd.nextInt(players))
            val ai = Ai(Random(rnd.nextLong()))
            var guard = 0
            while (!g.round.over && guard++ < 200) {
                val r = g.round
                if (r.stockLeft() == 0 && r.turn == 0 && Cards.count(r.hand[0]) >= 2) return g
                g.play(ai.heuristic(r, r.turn))
            }
        }
    }
}
