package uz.burkozel.games

import uz.burkozel.engine.Evaluation
import uz.burkozel.engine.Move
import java.util.Random

/**
 * Thinks for every game in the same way: the cards it can not know are dealt again many times, and every possible move is played to the end
 * of the round. It never looks at hidden cards.
 */
class Brain(private val rnd: Random) {
    fun evaluate(real: Deal, least: Int, ms: Long, stop: () -> Boolean = { false }): Evaluation {
        val p = real.turn
        val moves = real.moves()
        val ev = DoubleArray(moves.size)
        if (moves.size <= 1) return Evaluation(moves, ev, 0)
        val end = System.currentTimeMillis() + ms
        var n = 0
        while ((n < least || System.currentTimeMillis() < end) && n < 1500) {
            if (stop()) break
            val g = real.guess(p, rnd)
            for (i in moves.indices) {
                val d = g.copy()
                d.apply(moves[i])
                finish(d)
                ev[i] += d.worth(p)
            }
            n++
        }
        if (n > 0) for (i in ev.indices) ev[i] /= n.toDouble()
        return Evaluation(moves, ev, n)
    }

    /** Plays on with quick moves. */
    fun finish(d: Deal) {
        var k = 0
        while (!d.over && k++ < 600) d.apply(d.quick(rnd))
    }

    companion object {
        /** Move of a bot: 0 easy, 1 medium, 2 strong. Works only on the given copy. */
        fun choose(copy: Deal, level: Int, seed: Long, stop: () -> Boolean = { false }): Move {
            val rnd = Random(seed)
            if (copy is Goat) return uz.burkozel.engine.Game.chooseBotMove(copy.round, level, seed, stop)
            if (level <= 0) return copy.quick(rnd)
            val e = if (level == 1) Brain(rnd).evaluate(copy, 12, 250, stop) else Brain(rnd).evaluate(copy, 40, 900, stop)
            if (e.moves.isEmpty()) return copy.quick(rnd)
            return e.best
        }
    }
}
