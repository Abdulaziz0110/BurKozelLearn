package uz.burkozel.engine

import java.util.Random

/** One possible action of the player to move. */
data class Move(val type: Int, val mask: Long, /** Further choice in the other games: a suit, a rank or a place on the table. */ val arg: Int = 0) {
    companion object {
        const val LEAD = 0
        const val UP = 1
        const val DOWN = 2
        const val SWAP = 3
        const val BURA = 4
    }
}

/** Result of evaluating every legal move with Monte-Carlo sampling. */
class Evaluation(val moves: List<Move>, val ev: DoubleArray, val samples: Int) {
    val bestIndex: Int = run {
        var b = 0
        for (i in ev.indices) if (ev[i] > ev[b]) b = i
        b
    }
    val best: Move get() = moves[bestIndex]
    val bestEv: Double get() = ev[bestIndex]

    fun indexOf(m: Move): Int = moves.indexOf(m)

    /** How much worse move m is than the best one (0 = best). Unknown move -> 0. */
    fun loss(m: Move): Double {
        val i = indexOf(m)
        if (i < 0) return 0.0
        return ev[bestIndex] - ev[i]
    }

    /** Indices sorted from best to worst. */
    fun ranking(): List<Int> = ev.indices.sortedByDescending { ev[it] }
}

/**
 * A fast heuristic policy (easy bots and rollouts) and a Monte-Carlo advisor that re-deals the cards the
 * player cannot know many times (weighting deals by what the opponents' face-down answers reveal) and
 * plays every candidate move to the end of the deal.
 */
class Ai(private val rnd: Random) {
    private val sim = Round()
    private val det = Round()
    private val pool = IntArray(36)

    // ================================================================== heuristic policy
    fun heuristic(r: Round, p: Int): Move {
        if (!r.trickActive) {
            if (r.canDeclareBura(p)) return Move(Move.BURA, 0)
            if (r.canSwap(p)) return Move(Move.SWAP, 0)
            return Move(Move.LEAD, heuristicLead(r, p))
        }
        return heuristicResponse(r, p)
    }

    private fun heuristicLead(r: Round, p: Int): Long {
        val h = r.hand[p]
        val t = r.trump
        var bestC = -1
        var bestV = Int.MAX_VALUE
        for (c in Cards.list(h)) {
            val v = keepValue(c, t)
            if (v < bestV) { bestV = v; bestC = c }
        }
        var m = Cards.bit(bestC)
        val max = r.maxLead()
        if (Cards.suit(bestC) != t && max > 1) {
            val same = h and Cards.suitMask(Cards.suit(bestC)) and m.inv()
            for (c in Cards.list(same)) {
                if (Cards.count(m) >= max) break
                if (Cards.points(c) == 0) m = m or Cards.bit(c)
            }
        }
        return m
    }

    private fun heuristicResponse(r: Round, p: Int): Move {
        val h = r.hand[p]
        val t = r.trump
        val partnerWins = r.teams && r.team(r.best) == r.team(p)
        val beat = if (partnerWins) 0L else cheapestBeat(h, r.bestMask, t)
        if (beat != 0L) return Move(Move.UP, beat)
        var m = 0L
        repeat(r.k) {
            var pick = -1
            var pv = if (partnerWins) Int.MIN_VALUE else Int.MAX_VALUE
            for (c in Cards.list(h and m.inv())) {
                if (partnerWins) {
                    val pts = if (Cards.suit(c) == t) -100 + Cards.rank(c) else Cards.points(c) * 10 - Cards.rank(c)
                    if (pts > pv) { pv = pts; pick = c }
                } else {
                    val v = keepValue(c, t)
                    if (v < pv) { pv = v; pick = c }
                }
            }
            if (pick >= 0) m = m or Cards.bit(pick)
        }
        return Move(Move.DOWN, m)
    }

    fun rollout(r: Round) {
        var guard = 0
        while (!r.over && guard++ < 400) {
            val p = r.turn
            apply(r, p, heuristic(r, p))
        }
    }

    // ================================================================== determinization
    /** Copies real into out and re-deals every card the viewer cannot know. Returns false on inconsistency. */
    fun determinize(real: Round, viewer: Int, out: Round): Boolean {
        out.copyFrom(real)
        val unknown = real.unknownTo(viewer)
        var np = 0
        for (c in Cards.list(unknown)) pool[np++] = c
        for (i in np - 1 downTo 1) {
            val j = rnd.nextInt(i + 1)
            val t = pool[i]; pool[i] = pool[j]; pool[j] = t
        }
        var q = 0
        for (i in 0 until real.n) {
            if (i == viewer) continue
            val keep = real.knownHeld[i] and real.hand[i]
            val need = Cards.count(real.hand[i]) - Cards.count(keep)
            var h = keep
            repeat(need) { if (q < np) h = h or Cards.bit(pool[q++]) }
            out.hand[i] = h
        }
        for (pos in real.stockPos until real.stockLen) {
            if (pos == real.stockLen - 2 && real.trumpInStock()) continue
            if (q < np) out.stock[pos] = pool[q++]
        }
        if (real.trickActive) {
            for (i in 0 until real.n) {
                if (i == viewer || real.up[i] || real.played[i] == 0L) continue
                val keep = real.played[i] and real.publicDown
                var d = keep
                repeat(Cards.count(real.played[i]) - Cards.count(keep)) { if (q < np) d = d or Cards.bit(pool[q++]) }
                out.played[i] = d
            }
        }
        for (w in 0 until real.n) {
            val keep = real.pinnedDown(viewer, w)
            var d = keep
            repeat(Cards.count(real.takenDown[w]) - Cards.count(keep)) { if (q < np) d = d or Cards.bit(pool[q++]) }
            out.taken[w] = (real.taken[w] and real.takenDown[w].inv()) or d
            out.takenDown[w] = d
        }
        return q == np
    }

    /** A deal in which nobody could have beaten what he answered face down; the best of a few when that is rare. */
    private fun deal(real: Round, viewer: Int, out: Round): Double {
        var w = 1.0
        for (i in 0 until 12) {
            determinize(real, viewer, out)
            w = likelihood(real, viewer, out)
            if (w >= 1.0) break
        }
        return w
    }

    /** Likelihood of the observed face-down answers under the sampled hands (1 = fully consistent). */
    fun likelihood(real: Round, viewer: Int, sample: Round): Double {
        var w = 1.0
        for (i in 0 until real.obsCount) {
            val p = real.obsPlayer[i]
            if (p == viewer || real.obsDrawn[i] != real.cardsDrawn[p]) continue
            val att = real.obsAttack[i]
            val t = real.obsTrump[i]
            // whoever can beat has to: face-down cards prove that there was no answer
            if (cheapestBeat(sample.hand[p], att, t) != 0L) w *= 0.001
        }
        return w
    }

    // ================================================================== Monte-Carlo advisor
    /**
     * Evaluates every legal move for the player to move. Runs at least minSamples deals, then continues
     * until timeMs has passed (max 2000 deals) or stop() returns true.
     */
    fun evaluate(real: Round, minSamples: Int, timeMs: Long, stop: () -> Boolean = { false }): Evaluation {
        val p = real.turn
        val moves = candidates(real, p)
        val ev = DoubleArray(moves.size)
        if (moves.size <= 1) return Evaluation(moves, ev, 0)
        val end = System.currentTimeMillis() + timeMs
        var samples = 0
        var wsum = 0.0
        while ((samples < minSamples || System.currentTimeMillis() < end) && samples < 2000) {
            if (stop()) break
            val w = deal(real, p, det)
            for (i in moves.indices) {
                sim.copyFrom(det)
                apply(sim, p, moves[i])
                rollout(sim)
                ev[i] += w * utility(sim, p)
            }
            wsum += w
            samples++
        }
        if (wsum > 0) for (i in ev.indices) ev[i] /= wsum
        return Evaluation(moves, ev, samples)
    }

    /** Probability (0..1) that at least one opponent of the viewer could beat lead. */
    fun beatProbabilityAny(real: Round, viewer: Int, lead: Long, samples: Int): Double {
        if (lead == 0L) return 0.0
        val opps = Coach.opponents(real, viewer).filter { real.hand[it] != 0L }
        var yes = 0.0
        var all = 0.0
        repeat(samples) {
            val w = deal(real, viewer, det)
            all += w
            if (opps.any { cheapestBeat(det.hand[it], lead, real.trump) != 0L }) yes += w
        }
        return if (all <= 0) 0.0 else yes / all
    }

    /** Probability (0..1) that player opp could beat the cards in lead, by sampling hidden hands. */
    fun beatProbability(real: Round, viewer: Int, opp: Int, lead: Long, samples: Int): Double {
        if (lead == 0L) return 0.0
        var yes = 0.0
        var all = 0.0
        val t = real.trump
        repeat(samples) {
            val w = deal(real, viewer, det)
            all += w
            if (cheapestBeat(det.hand[opp], lead, t) != 0L) yes += w
        }
        return if (all <= 0) 0.0 else yes / all
    }

    companion object {
        /** Card value for keeping/throwing: higher = more valuable to keep. */
        fun keepValue(c: Int, trump: Int): Int {
            var v = Cards.points(c) * 2 + Cards.rank(c)
            if (Cards.suit(c) == trump) v += 30
            return v
        }

        fun strength(c: Int, t: Int): Int = (if (Cards.suit(c) == t) 100 else 0) + Cards.rank(c)

        /** The beating set that loses least value, or 0 if hand cannot beat att. */
        fun cheapestBeat(hand: Long, att: Long, t: Int): Long {
            val a = Cards.list(att).sortedByDescending { strength(it, t) }
            if (a.isEmpty() || Cards.count(hand) < a.size) return 0L
            var used = 0L
            for (x in a) {
                var pick = -1
                var pv = Int.MAX_VALUE
                for (c in Cards.list(hand and used.inv())) {
                    if (!Cards.beatsCard(c, x, t)) continue
                    val v = keepValue(c, t)
                    if (v < pv) { pv = v; pick = c }
                }
                if (pick < 0) return exhaustiveBeat(hand, att, t)
                used = used or Cards.bit(pick)
            }
            return used
        }

        private fun exhaustiveBeat(hand: Long, att: Long, t: Int): Long {
            val n = Cards.count(att)
            val h = Cards.list(hand)
            var best = 0L
            var bestV = Int.MAX_VALUE
            for (s in 0 until (1 shl h.size)) {
                if (Integer.bitCount(s) != n) continue
                var d = 0L
                var v = 0
                for (i in h.indices) if (s and (1 shl i) != 0) { d = d or Cards.bit(h[i]); v += keepValue(h[i], t) }
                if (v < bestV && Cards.beats(d, att, t)) { bestV = v; best = d }
            }
            return best
        }

        fun apply(r: Round, p: Int, m: Move) {
            when (m.type) {
                Move.LEAD -> r.lead(p, m.mask)
                Move.UP -> r.respond(p, m.mask, true)
                Move.DOWN -> r.respond(p, m.mask, false)
                Move.SWAP -> r.swap(p)
                else -> r.declareBura(p)
            }
        }

        fun isLegal(r: Round, p: Int, m: Move): Boolean = when (m.type) {
            Move.LEAD -> r.isLegalLead(p, m.mask)
            Move.UP -> r.isLegalResponse(p, m.mask, true)
            Move.DOWN -> r.isLegalResponse(p, m.mask, false)
            Move.SWAP -> r.canSwap(p)
            else -> r.canDeclareBura(p)
        }

        /** All legal actions for player p. */
        fun candidates(r: Round, p: Int): List<Move> {
            val out = ArrayList<Move>()
            if (r.over || r.turn != p) return out
            if (!r.trickActive) {
                if (r.canDeclareBura(p)) out.add(Move(Move.BURA, 0))
                if (r.canSwap(p)) out.add(Move(Move.SWAP, 0))
                val max = r.maxLead()
                for (s in 0 until 4) {
                    val c = Cards.list(r.hand[p] and Cards.suitMask(s))
                    for (sub in 1 until (1 shl c.size)) {
                        if (Integer.bitCount(sub) > max) continue
                        var mk = 0L
                        for (i in c.indices) if (sub and (1 shl i) != 0) mk = mk or Cards.bit(c[i])
                        out.add(Move(Move.LEAD, mk))
                    }
                }
                return out
            }
            val h = Cards.list(r.hand[p])
            val throwing = r.mayThrow(p)
            for (sub in 1 until (1 shl h.size)) {
                if (Integer.bitCount(sub) != r.k) continue
                var mk = 0L
                for (i in h.indices) if (sub and (1 shl i) != 0) mk = mk or Cards.bit(h[i])
                if (Cards.beats(mk, r.bestMask, r.trump)) out.add(Move(Move.UP, mk))
                if (throwing) out.add(Move(Move.DOWN, mk))
            }
            return out
        }

        /** Penalty difference dominates, point difference breaks ties. */
        fun utility(r: Round, p: Int): Double {
            val myPen = r.penalty(p)
            val myPts = r.sidePoints(p)
            var oppPen = 0.0
            var oppPts = 0.0
            var opp = 0
            for (i in 0 until r.n) {
                if (r.team(i) == r.team(p)) continue
                if (r.teams && i >= 2) continue
                oppPen += r.penalty(i)
                oppPts += r.sidePoints(i)
                opp++
            }
            if (opp > 0) { oppPen /= opp; oppPts /= opp }
            return 10.0 * (oppPen - myPen) + (myPts - oppPts) / 4.0
        }
    }
}
