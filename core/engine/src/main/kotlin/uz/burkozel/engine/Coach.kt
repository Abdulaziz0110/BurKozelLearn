package uz.burkozel.engine

/** Card counting and probabilities from one player's point of view (pure numbers, no text). */
object Coach {

    /** Hand slots of player p whose cards are unknown to everybody else. */
    fun hiddenSlots(r: Round, p: Int): Int = Cards.count(r.hand[p]) - Cards.count(r.knownHeld[p] and r.hand[p])

    /** P(at least one of t "good" cards among h drawn from U) = 1 - C(U-t,h)/C(U,h). */
    fun probAtLeastOne(u: Int, t: Int, h: Int): Double {
        if (u <= 0 || t <= 0 || h <= 0) return 0.0
        val hh = minOf(h, u)
        var none = 1.0
        for (i in 0 until hh) none *= (u - t - i).toDouble() / (u - i)
        if (none < 0) none = 0.0
        return 1 - none
    }

    /** Expected number of good cards in the hand: h * t / U (the quick mental estimate). */
    fun expected(u: Int, t: Int, h: Int): Double = if (u <= 0) 0.0 else h.toDouble() * t / u

    /** Probability that player p holds at least one card of mask m, seen by viewer. */
    fun probAny(r: Round, viewer: Int, p: Int, m: Long): Double {
        if (r.knownHeld[p] and r.hand[p] and m != 0L) return 1.0
        val u = r.unknownTo(viewer)
        return probAtLeastOne(Cards.count(u), Cards.count(u and m), hiddenSlots(r, p))
    }

    fun probCard(r: Round, viewer: Int, p: Int, c: Int): Double {
        if (r.hand[p] and r.knownHeld[p] and Cards.bit(c) != 0L) return 1.0
        val u = r.unknownTo(viewer)
        if (u and Cards.bit(c) == 0L) return 0.0
        val uc = Cards.count(u)
        return if (uc == 0) 0.0 else hiddenSlots(r, p).toDouble() / uc
    }

    /** Unknown cards that beat single card c (higher of the same suit, or any trump if c is not trump). */
    fun beatersOf(r: Round, viewer: Int, c: Int): Long {
        val u = r.unknownTo(viewer)
        var m = 0L
        for (x in Cards.list(u)) if (Cards.beatsCard(x, c, r.trump)) m = m or Cards.bit(x)
        return m
    }

    /** Probability that the last hidden card has suit s (it decides the new trump). */
    fun hiddenSuitProbability(r: Round, viewer: Int, s: Int): Double {
        if (r.hDrawn) return if (Cards.suit(r.hCard) == s) 1.0 else 0.0
        val u = r.unknownTo(viewer)
        val uc = Cards.count(u)
        return if (uc == 0) 0.0 else Cards.count(u and Cards.suitMask(s)).toDouble() / uc
    }

    /** Points in all cards the viewer has not seen = 120 - every point he has seen. */
    fun hiddenPoints(r: Round, viewer: Int): Int = Cards.pointsOf(r.unknownTo(viewer))

    /** Largest possible points hidden in side p's unknown buried cards. */
    fun maxBuriedPoints(r: Round, viewer: Int, p: Int): Int =
        Cards.maxPointsOfAny(r.unknownTo(viewer), r.unknownBuriedCount(viewer, p))

    /** Unseen trumps (cards of the trump suit whose place the viewer does not know). */
    fun unseenTrumps(r: Round, viewer: Int): Int = Cards.count(r.unknownTo(viewer) and Cards.suitMask(r.trump))

    /** Opponents of p (one representative per opposing team). */
    fun opponents(r: Round, p: Int): IntArray {
        val out = ArrayList<Int>()
        for (i in 0 until r.n) if (r.team(i) != r.team(p)) out.add(i)
        return out.toIntArray()
    }

    /** Snapshot for the "card tracker" panel. */
    class Tracker(
        val unseenBySuit: LongArray,
        val oppTrumpProb: DoubleArray,
        val oppAceProb: DoubleArray,
        val oppTenProb: DoubleArray,
        val visiblePoints: IntArray,
        val unknownBuried: IntArray,
        val hiddenPoints: Int,
        val trumpStay: Double,
    )

    fun tracker(r: Round, viewer: Int): Tracker {
        val u = r.unknownTo(viewer)
        val bySuit = LongArray(4) { u and Cards.suitMask(it) }
        val trumps = Cards.suitMask(r.trump)
        val ace = Cards.card(r.trump, Cards.ACE)
        val ten = Cards.card(r.trump, Cards.TEN)
        val tp = DoubleArray(r.n)
        val ap = DoubleArray(r.n)
        val xp = DoubleArray(r.n)
        val vis = IntArray(r.n)
        val ub = IntArray(r.n)
        for (p in 0 until r.n) {
            if (p != viewer) {
                tp[p] = probAny(r, viewer, p, trumps)
                ap[p] = probCard(r, viewer, p, ace)
                xp[p] = probCard(r, viewer, p, ten)
            }
            vis[p] = Cards.pointsOf(r.taken[p] and r.knownTo(viewer))
            ub[p] = Cards.count(r.takenDown[p] and r.pinnedDown(viewer, p).inv())
        }
        return Tracker(bySuit, tp, ap, xp, vis, ub, Cards.pointsOf(u), hiddenSuitProbability(r, viewer, r.trump))
    }
}
