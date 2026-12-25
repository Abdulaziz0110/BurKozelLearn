package uz.burkozel.engine

import java.util.Random

/** Kinds of training questions. Each one trains one mental skill. */
enum class QType {
    POINTS_OF_SET,   // sum the points of some cards
    BEATS,           // can these cards beat those
    MY_POINTS,       // my side's points that I have seen
    OPP_POINTS,      // an opponent's points that I have seen
    UNSEEN_HIGH,     // which aces and tens are still unseen
    TRUMPS_UNSEEN,   // how many trumps are still unseen
    HIDDEN_POINTS,   // points in all unseen cards (120 - seen)
    MAX_BURIED,      // most points that can hide in my unknown buried cards
    NEED_POINTS,     // points still needed for the next threshold
    TRUMP_STAY,      // probability that the trump suit survives the hidden card
    OPP_TRUMP_PROB,  // probability that an opponent holds a trump
    LEAD_BEAT_PROB,  // probability that an opponent can beat a lead card
    BEST_MOVE,       // pick the best move
    HIDDEN_RECEIVER, // who gets the hidden last card
}

enum class AnswerKind { NUMBER, CHOICE, CARDS }

sealed class Choice {
    data class Range(val lo: Int, val hi: Int) : Choice()
    data class YesNo(val yes: Boolean) : Choice()
    data class MoveChoice(val move: Move, val loss: Double) : Choice()
    data class PlayerChoice(val player: Int) : Choice()
}

/**
 * A question about a position. Facts are numbers the explanation shows (meaning depends on the type,
 * see the comments in [QuestionFactory]).
 */
class Question(
    val type: QType,
    val kind: AnswerKind,
    val trump: Int,
    val subject: Long = 0L,
    val attack: Long = 0L,
    val player: Int = -1,
    val choices: List<Choice> = emptyList(),
    val correctNumber: Int = 0,
    val correctIndex: Int = -1,
    val correctCards: Long = 0L,
    val cardPool: Long = 0L,
    val facts: IntArray = IntArray(0),
) {
    fun gradeNumber(v: Int): Boolean = v == correctNumber
    fun gradeCards(m: Long): Boolean = m == correctCards
    fun gradeChoice(i: Int): Boolean {
        if (i < 0 || i >= choices.size) return false
        val c = choices[i]
        if (c is Choice.MoveChoice) return c.loss <= BEST_MOVE_TOLERANCE
        return i == correctIndex
    }

    companion object {
        /** A move within this many utility units of the best counts as correct. */
        const val BEST_MOVE_TOLERANCE = 1.5
        val BUCKETS = listOf(Choice.Range(0, 25), Choice.Range(25, 50), Choice.Range(50, 75), Choice.Range(75, 100))

        fun bucketIndex(percent: Int): Int = when {
            percent < 25 -> 0
            percent < 50 -> 1
            percent < 75 -> 2
            else -> 3
        }
    }
}

object QuestionFactory {
    private fun pct(p: Double): Int = (p * 100 + 0.5).toInt()

    /** Questions that need no game history: card values and beating rules. */
    fun basic(type: QType, rnd: Random): Question {
        val trump = rnd.nextInt(4)
        return when (type) {
            QType.POINTS_OF_SET -> {
                val n = 2 + rnd.nextInt(4)
                val m = randomCards(rnd, n, 0L)
                Question(type, AnswerKind.NUMBER, trump, subject = m, correctNumber = Cards.pointsOf(m))
            }
            else -> {
                val k = 1 + rnd.nextInt(3)
                val att = randomSameSuit(rnd, k)
                // half of the time make a beating answer, otherwise random cards
                var def = 0L
                if (rnd.nextBoolean()) {
                    for (a in Cards.list(att)) {
                        val opts = (0 until 36).filter { !Cards.has(att or def, it) && Cards.beatsCard(it, a, trump) }
                        if (opts.isNotEmpty()) def = def or Cards.bit(opts[rnd.nextInt(opts.size)])
                    }
                }
                while (Cards.count(def) < k) def = def or randomCards(rnd, 1, att or def)
                val yes = Cards.beats(def, att, trump)
                val ch = listOf(Choice.YesNo(true), Choice.YesNo(false))
                Question(QType.BEATS, AnswerKind.CHOICE, trump, subject = def, attack = att, choices = ch, correctIndex = if (yes) 0 else 1)
            }
        }
    }

    private fun randomCards(rnd: Random, n: Int, exclude: Long): Long {
        var m = 0L
        while (Cards.count(m) < n) {
            val c = rnd.nextInt(36)
            if (!Cards.has(exclude, c)) m = m or Cards.bit(c)
        }
        return m
    }

    private fun randomSameSuit(rnd: Random, n: Int): Long {
        val s = rnd.nextInt(4)
        var m = 0L
        while (Cards.count(m) < n) m = m or Cards.bit(Cards.card(s, rnd.nextInt(9)))
        return m
    }

    /** True if a question of this type makes sense for viewer in this position. */
    fun applicable(type: QType, r: Round, viewer: Int): Boolean = when (type) {
        QType.POINTS_OF_SET, QType.BEATS -> true
        QType.MY_POINTS, QType.OPP_POINTS, QType.UNSEEN_HIGH, QType.TRUMPS_UNSEEN, QType.HIDDEN_POINTS -> r.trickNo > 0
        QType.MAX_BURIED -> r.unknownBuriedCount(viewer, viewer) > 0
        QType.NEED_POINTS -> Round.nextThreshold(r.visibleSidePoints(viewer, viewer)) > 0
        QType.TRUMP_STAY -> !r.hDrawn && r.trickNo > 0
        QType.OPP_TRUMP_PROB -> Coach.opponents(r, viewer).any { Coach.hiddenSlots(r, it) > 0 }
        QType.LEAD_BEAT_PROB -> !r.trickActive && r.turn == viewer && r.n == 2 && Coach.hiddenSlots(r, 1 - viewer) > 0
        QType.BEST_MOVE -> r.turn == viewer && !r.over
        QType.HIDDEN_RECEIVER -> !r.hDrawn && !r.trickActive && r.hiddenReceiverIf(viewer, 1) >= 0
    }

    /**
     * Builds a question about the position for the viewer. BEST_MOVE needs an evaluation.
     * Facts per type:
     *  MY_POINTS/OPP_POINTS: [unknown buried cards of that side]
     *  TRUMPS_UNSEEN: [trumps seen face up, trumps in my hand, 1 if open trump card is still under the stock]
     *  HIDDEN_POINTS: [points seen]
     *  MAX_BURIED: [unknown buried cards]
     *  NEED_POINTS: [seen points, threshold]
     *  TRUMP_STAY: [unseen cards of trump suit, all unseen cards, percent]
     *  OPP_TRUMP_PROB / LEAD_BEAT_PROB: [U, t, h, percent, expected*10, 1 if a card is publicly known]
     *  HIDDEN_RECEIVER: [assumed trick winner]
     */
    fun make(type: QType, r: Round, viewer: Int, rnd: Random, eval: Evaluation? = null): Question? {
        if (!applicable(type, r, viewer)) return null
        val t = r.trump
        val unknown = r.unknownTo(viewer)
        return when (type) {
            QType.POINTS_OF_SET, QType.BEATS -> basic(type, rnd)
            QType.MY_POINTS -> Question(
                type, AnswerKind.NUMBER, t, player = viewer, correctNumber = r.visibleSidePoints(viewer, viewer),
                facts = intArrayOf(r.unknownBuriedCount(viewer, viewer)),
            )
            QType.OPP_POINTS -> {
                val opps = Coach.opponents(r, viewer)
                val p = opps[rnd.nextInt(opps.size)]
                Question(
                    type, AnswerKind.NUMBER, t, player = p, correctNumber = r.visibleSidePoints(viewer, p),
                    facts = intArrayOf(r.unknownBuriedCount(viewer, p)),
                )
            }
            QType.UNSEEN_HIGH -> Question(
                type, AnswerKind.CARDS, t, cardPool = Cards.HIGH, correctCards = Cards.HIGH and unknown,
            )
            QType.TRUMPS_UNSEEN -> {
                val tm = Cards.suitMask(t)
                val open = if (r.trumpInStock() && Cards.suit(r.stock[r.stockLen - 2]) == t) 1 else 0
                Question(
                    type, AnswerKind.NUMBER, t, correctNumber = Cards.count(unknown and tm),
                    facts = intArrayOf(Cards.count(r.seenUp and tm), Cards.count(r.hand[viewer] and tm), open),
                )
            }
            QType.HIDDEN_POINTS -> {
                val hp = Cards.pointsOf(unknown)
                Question(type, AnswerKind.NUMBER, t, correctNumber = hp, facts = intArrayOf(Cards.TOTAL_POINTS - hp))
            }
            QType.MAX_BURIED -> {
                val nb = r.unknownBuriedCount(viewer, viewer)
                Question(type, AnswerKind.NUMBER, t, correctNumber = Coach.maxBuriedPoints(r, viewer, viewer), facts = intArrayOf(nb))
            }
            QType.NEED_POINTS -> {
                val v = r.visibleSidePoints(viewer, viewer)
                val th = Round.nextThreshold(v)
                Question(type, AnswerKind.NUMBER, t, correctNumber = th - v, facts = intArrayOf(v, th))
            }
            QType.TRUMP_STAY -> {
                val u = Cards.count(unknown)
                val ts = Cards.count(unknown and Cards.suitMask(t))
                val p = pct(if (u == 0) 0.0 else ts.toDouble() / u)
                Question(type, AnswerKind.CHOICE, t, choices = Question.BUCKETS, correctIndex = Question.bucketIndex(p), facts = intArrayOf(ts, u, p))
            }
            QType.OPP_TRUMP_PROB -> {
                val opps = Coach.opponents(r, viewer).filter { Coach.hiddenSlots(r, it) > 0 }
                val p = opps[rnd.nextInt(opps.size)]
                val u = Cards.count(unknown)
                val tt = Cards.count(unknown and Cards.suitMask(t))
                val h = Coach.hiddenSlots(r, p)
                val known = r.knownHeld[p] and r.hand[p] and Cards.suitMask(t) != 0L
                val prob = if (known) 100 else pct(Coach.probAtLeastOne(u, tt, h))
                Question(
                    type, AnswerKind.CHOICE, t, player = p, choices = Question.BUCKETS, correctIndex = Question.bucketIndex(prob),
                    facts = intArrayOf(u, tt, h, prob, (Coach.expected(u, tt, h) * 10 + 0.5).toInt(), if (known) 1 else 0),
                )
            }
            QType.LEAD_BEAT_PROB -> {
                val hand = Cards.list(r.hand[viewer])
                val nonTrump = hand.filter { Cards.suit(it) != t }
                val pickFrom = if (nonTrump.isNotEmpty()) nonTrump else hand.toList()
                val c = pickFrom[rnd.nextInt(pickFrom.size)]
                val opp = 1 - viewer
                val u = Cards.count(unknown)
                val beaters = Coach.beatersOf(r, viewer, c)
                val knownBeat = Cards.list(r.knownHeld[opp] and r.hand[opp]).any { Cards.beatsCard(it, c, t) }
                val tt = Cards.count(beaters)
                val h = Coach.hiddenSlots(r, opp)
                val prob = if (knownBeat) 100 else pct(Coach.probAtLeastOne(u, tt, h))
                Question(
                    type, AnswerKind.CHOICE, t, subject = Cards.bit(c), player = opp, choices = Question.BUCKETS,
                    correctIndex = Question.bucketIndex(prob),
                    facts = intArrayOf(u, tt, h, prob, (Coach.expected(u, tt, h) * 10 + 0.5).toInt(), if (knownBeat) 1 else 0),
                )
            }
            QType.BEST_MOVE -> {
                if (eval == null || eval.moves.size < 2) return null
                val rank = eval.ranking()
                val picked = ArrayList<Int>()
                picked.add(rank[0])
                // one close alternative, one clearly worse, one random
                if (rank.size > 1) picked.add(rank[1])
                if (rank.size > 2) picked.add(rank[rank.size - 1])
                if (rank.size > 3) {
                    val mid = rank[2 + rnd.nextInt(rank.size - 3)]
                    if (!picked.contains(mid)) picked.add(mid)
                }
                // shuffle
                for (i in picked.size - 1 downTo 1) {
                    val j = rnd.nextInt(i + 1)
                    val x = picked[i]; picked[i] = picked[j]; picked[j] = x
                }
                val choices = picked.map { Choice.MoveChoice(eval.moves[it], eval.bestEv - eval.ev[it]) }
                Question(type, AnswerKind.CHOICE, t, choices = choices, correctIndex = picked.indexOf(rank[0]))
            }
            QType.HIDDEN_RECEIVER -> {
                val w = rnd.nextInt(r.n)
                val who = r.hiddenReceiverIf(w, 1)
                if (who < 0) return null
                val ch = (0 until r.n).map { Choice.PlayerChoice(it) }
                Question(type, AnswerKind.CHOICE, t, choices = ch, correctIndex = who, facts = intArrayOf(w))
            }
        }
    }
}
