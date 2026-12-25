package uz.burkozel.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Random

class EngineTest {

    private fun allCards(r: Round): Long {
        var m = 0L
        for (i in 0 until r.n) m = m or r.hand[i] or r.taken[i]
        if (r.trickActive) for (i in 0 until r.n) m = m or r.played[i]
        for (pos in r.stockPos until r.stockLen) m = m or Cards.bit(r.stock[pos])
        return m
    }

    private fun countAll(r: Round): Int {
        var c = 0
        for (i in 0 until r.n) c += Cards.count(r.hand[i]) + Cards.count(r.taken[i])
        if (r.trickActive) for (i in 0 until r.n) c += Cards.count(r.played[i])
        return c + r.stockLeft()
    }

    @Test
    fun cardValues() {
        assertEquals(120, Cards.pointsOf(Cards.ALL))
        assertEquals(84, Cards.pointsOf(Cards.HIGH))
        assertEquals(11, Cards.points(Cards.card(2, Cards.ACE)))
        assertEquals(0, Cards.points(Cards.card(1, 3)))
        assertTrue(Cards.beatsCard(Cards.card(0, 1), Cards.card(0, 0), 3))
        assertFalse(Cards.beatsCard(Cards.card(1, 8), Cards.card(0, 0), 3))
        assertTrue(Cards.beatsCard(Cards.card(3, 0), Cards.card(0, 8), 3))
        assertFalse(Cards.beatsCard(Cards.card(3, 0), Cards.card(3, 1), 3))
        // two cards: 7 and T of pika vs 8 pika and 6 chervi (trump chervi) -> 8 beats 7, 6 trump beats T
        val att = Cards.maskOf(Cards.card(0, 1), Cards.card(0, 8))
        assertTrue(Cards.beats(Cards.maskOf(Cards.card(0, 2), Cards.card(3, 0)), att, 3))
        assertFalse(Cards.beats(Cards.maskOf(Cards.card(0, 2), Cards.card(1, 0)), att, 3))
    }

    @Test
    fun penalties() {
        assertEquals(6, Round.penaltyFor(0))
        assertEquals(4, Round.penaltyFor(2))
        assertEquals(4, Round.penaltyFor(29))
        assertEquals(2, Round.penaltyFor(30))
        assertEquals(2, Round.penaltyFor(59))
        assertEquals(0, Round.penaltyFor(60))
        assertEquals(1, Round.nextThreshold(0))
        assertEquals(30, Round.nextThreshold(12))
        assertEquals(60, Round.nextThreshold(45))
        assertEquals(-1, Round.nextThreshold(61))
    }

    @Test
    fun randomGamesKeepInvariants() {
        val rnd = Random(1)
        val ai = Ai(Random(2))
        for (g in 0 until 3000) {
            val players = 2 + g % 3
            val r = Round()
            r.deal(rnd, players, g % 2 == 0, rnd.nextInt(players))
            assertEquals(if (players == 4) 4 else 5, Cards.count(r.hand[0]))
            assertEquals(r.trump, Cards.suit(r.trumpCard))
            var guard = 0
            while (!r.over) {
                assertTrue(guard++ < 300)
                val p = r.turn
                val m = ai.heuristic(r, p)
                assertTrue("illegal $m", Ai.isLegal(r, p, m))
                val hiddenBefore = r.hDrawn
                Ai.apply(r, p, m)
                assertEquals(36, countAll(r))
                assertEquals(Cards.ALL, allCards(r))
                if (!hiddenBefore && r.hDrawn) {
                    assertEquals(Cards.suit(r.hCard), r.trump)
                    if (players == 2) assertTrue("loser draws hidden card", r.trumpChanger != r.lastWinner)
                }
            }
            var sum = 0
            for (i in 0 until players) sum += Cards.pointsOf(r.taken[i])
            assertEquals(120, sum)
            assertEquals(Cards.ALL, r.taken[0] or r.taken[1] or r.taken[2] or r.taken[3])
        }
    }

    @Test
    fun hiddenReceiverPrediction() {
        val rnd = Random(7)
        val ai = Ai(Random(8))
        var checked = 0
        for (g in 0 until 2000) {
            val players = 2 + g % 3
            val r = Round()
            r.deal(rnd, players, false, rnd.nextInt(players))
            var atLead: Round? = null
            while (!r.over) {
                if (!r.trickActive) atLead = r.copy()
                val hb = r.hDrawn
                val m = ai.heuristic(r, r.turn)
                Ai.apply(r, r.turn, m)
                if (!hb && r.hDrawn && m.type != Move.SWAP && m.type != Move.BURA) {
                    val a = atLead ?: continue
                    // all players had cards (else counts differ in edge cases)
                    var allIn = true
                    for (i in 0 until players) if (a.hand[i] == 0L || Cards.count(a.hand[i]) < r.k) allIn = false
                    if (allIn) {
                        assertEquals(r.trumpChanger, a.hiddenReceiverIf(r.lastWinner, r.k))
                        checked++
                    }
                }
            }
        }
        assertTrue(checked > 500)
    }

    @Test
    fun swapAndBura() {
        // deck: trump card (second last) = T chervi, player 0 holds 6 chervi
        val deck = IntArray(36) { it }
        val aceH = Cards.card(3, Cards.ACE)
        val sixH = Cards.card(3, Cards.SIX)
        fun put(card: Int, pos: Int) {
            val i = deck.indexOf(card)
            val t = deck[pos]; deck[pos] = card; deck[i] = t
        }
        put(sixH, 0)
        put(aceH, 34)
        val r = Round()
        r.dealFixed(deck, 2, false, 0)
        assertEquals(aceH, r.trumpCard)
        assertTrue(Cards.has(r.hand[0], sixH))
        assertTrue(r.canSwap(0))
        r.swap(0)
        assertTrue(Cards.has(r.hand[0], aceH))
        assertEquals(sixH, r.stock[r.stockLen - 2])
        assertFalse(r.canSwap(0))
        assertTrue(Cards.has(r.knownTo(1), aceH))

        // Bura: give player 0 four trumps
        // trump = pika (second last card = 5); player 0 gets cards 1,2,3,4 (hands are dealt round-robin)
        val r2 = Round()
        val order = intArrayOf(1, 20, 2, 21, 3, 22, 4, 23, 30, 24)
        val rest = (0 until 36).filter { it !in order }.toMutableList()
        rest.remove(5); rest.add(rest.size - 1, 5) // second last = 5 (pika) -> trump pika
        val deck2 = order + rest.toIntArray()
        assertEquals(36, deck2.distinct().size)
        r2.dealFixed(deck2, 2, false, 0)
        assertEquals(0, r2.trump)
        assertTrue(r2.canDeclareBura(0))
        r2.declareBura(0)
        assertTrue(r2.over)
        assertEquals(120, Cards.pointsOf(r2.taken[0]))
    }

    @Test
    fun determinizationIsConsistent() {
        val rnd = Random(3)
        val ai = Ai(Random(4))
        for (g in 0 until 400) {
            val players = 2 + g % 3
            val game = Scenarios.play(rnd, players, players == 4 && g % 2 == 0, rnd.nextInt(6), g % 3 == 0)
            val r = game.round
            if (r.over) continue
            val out = Round()
            for (s in 0 until 5) {
                assertTrue(ai.determinize(r, 0, out))
                assertEquals(36, countAll(out))
                assertEquals(Cards.ALL, allCards(out))
                assertEquals(r.hand[0], out.hand[0])
                for (i in 0 until players) {
                    assertEquals(Cards.count(r.hand[i]), Cards.count(out.hand[i]))
                    assertEquals(Cards.pointsOf(r.taken[i] and r.knownTo(0)), Cards.pointsOf(out.taken[i] and r.knownTo(0)))
                }
                val w = ai.likelihood(r, 0, out)
                assertTrue(w > 0 && w <= 1.0)
            }
        }
    }

    @Test
    fun probabilityFormulaMatchesBruteForce() {
        // U=6, t=2, h=3: P(at least one) = 1 - C(4,3)/C(6,3) = 1 - 4/20 = 0.8
        assertEquals(0.8, Coach.probAtLeastOne(6, 2, 3), 1e-9)
        assertEquals(0.0, Coach.probAtLeastOne(10, 0, 3), 1e-9)
        assertEquals(1.0, Coach.probAtLeastOne(5, 3, 3), 1e-9)
        val rnd = Random(9)
        var hit = 0
        val trials = 200000
        for (i in 0 until trials) {
            // 25 cards, 7 good, draw 5
            var good = 7
            var left = 25
            var got = false
            for (j in 0 until 5) {
                if (rnd.nextInt(left) < good) { got = true; good-- }
                left--
            }
            if (got) hit++
        }
        assertEquals(Coach.probAtLeastOne(25, 7, 5), hit.toDouble() / trials, 0.01)
    }

    @Test
    fun questionsAreAnsweredByTheirOwnKey() {
        val rnd = Random(11)
        val ai = Ai(Random(12))
        var made = 0
        for (g in 0 until 300) {
            val players = 2 + g % 3
            val game = Scenarios.play(rnd, players, false, 1 + rnd.nextInt(8))
            val r = game.round
            if (r.over) continue
            for (type in QType.values()) {
                val ev = if (type == QType.BEST_MOVE) ai.evaluate(r, 4, 0) else null
                val q = QuestionFactory.make(type, r, 0, rnd, ev) ?: continue
                made++
                when (q.kind) {
                    AnswerKind.NUMBER -> {
                        assertTrue(q.gradeNumber(q.correctNumber))
                        assertFalse(q.gradeNumber(q.correctNumber + 1))
                    }
                    AnswerKind.CARDS -> {
                        assertTrue(q.gradeCards(q.correctCards))
                        assertEquals(0L, q.correctCards and q.cardPool.inv())
                    }
                    AnswerKind.CHOICE -> assertTrue(q.gradeChoice(q.correctIndex))
                }
                if (type == QType.TRUMPS_UNSEEN) {
                    // 9 trumps = unseen + seen face up + mine + open card + others I know of
                    assertTrue(q.correctNumber + q.facts[0] + q.facts[1] + q.facts[2] <= 9)
                }
                if (type == QType.HIDDEN_POINTS) assertEquals(120, q.correctNumber + q.facts[0])
            }
        }
        assertTrue(made > 1500)
    }

    @Test
    fun graderStars() {
        val s = SessionStats()
        repeat(10) { s.addAnswer(true) }
        s.addDecision(0.2)
        val v = Grader.judge(s, Criteria(minQuizPercent = 80, maxAvgLoss = 2.0))
        assertTrue(v.passed)
        assertEquals(3, v.stars)
        s.addAnswer(false); s.addAnswer(false); s.addAnswer(false)
        val v2 = Grader.judge(s, Criteria(minQuizPercent = 80))
        assertFalse(v2.passed)
        assertEquals(listOf(FailReason.QUIZ_ACCURACY), v2.reasons)
        assertEquals(0, Grader.skillScore(0, 0))
        assertEquals(83, Grader.skillScore(10, 10))
    }

    @Test
    fun monteCarloBeatsHeuristic() {
        val rnd = Random(21)
        var mcPen = 0
        var hPen = 0
        val deals = 120
        for (g in 0 until deals) {
            val seed = rnd.nextLong()
            // play the same deal twice with the MC player in seat 0 and then in seat 1
            for (mcSeat in 0 until 2) {
                val r = Round()
                r.deal(Random(seed), 2, false, g % 2)
                val ai = Ai(Random(seed + 1))
                while (!r.over) {
                    val p = r.turn
                    val m = if (p == mcSeat) ai.evaluate(r.copy(), 24, 0).best else ai.heuristic(r, p)
                    Ai.apply(r, p, m)
                }
                mcPen += r.penalty(mcSeat)
                hPen += r.penalty(1 - mcSeat)
            }
        }
        println("MC penalty ${mcPen.toDouble() / (2 * deals)} vs heuristic ${hPen.toDouble() / (2 * deals)}")
        assertTrue(mcPen < hPen)
    }
}
