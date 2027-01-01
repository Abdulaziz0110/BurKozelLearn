package uz.burkozel.engine

/** Everything measured during a training session (a drill or some rounds of play). */
class SessionStats {
    var decisions = 0
    var mistakes = 0
    var lossSum = 0.0
    var quizCorrect = 0
    var quizTotal = 0
    var rounds = 0
    var myPenalty = 0
    var oppPenalty = 0

    fun addDecision(loss: Double) {
        decisions++
        lossSum += loss
        if (loss > Question.BEST_MOVE_TOLERANCE) mistakes++
    }

    fun addAnswer(correct: Boolean) {
        quizTotal++
        if (correct) quizCorrect++
    }

    fun copy(): SessionStats = SessionStats().also {
        it.decisions = decisions
        it.mistakes = mistakes
        it.lossSum = lossSum
        it.quizCorrect = quizCorrect
        it.quizTotal = quizTotal
        it.rounds = rounds
        it.myPenalty = myPenalty
        it.oppPenalty = oppPenalty
    }

    fun quizPercent(): Int = if (quizTotal == 0) 100 else (quizCorrect * 100 + quizTotal / 2) / quizTotal
    fun avgLoss(): Double = if (decisions == 0) 0.0 else lossSum / decisions
}

/** Requirements to pass a step. */
data class Criteria(
    val minQuizPercent: Int = 0,
    val minQuestions: Int = 0,
    val maxAvgLoss: Double = 1000.0,
    val notWorseThanOpponents: Boolean = false,
)

enum class FailReason { QUIZ_ACCURACY, TOO_FEW_QUESTIONS, DECISION_LOSS, PENALTY }

class Verdict(val passed: Boolean, val stars: Int, val reasons: List<FailReason>)

object Grader {
    fun judge(s: SessionStats, c: Criteria): Verdict {
        val reasons = ArrayList<FailReason>()
        if (s.quizTotal < c.minQuestions) reasons.add(FailReason.TOO_FEW_QUESTIONS)
        if (s.quizPercent() < c.minQuizPercent) reasons.add(FailReason.QUIZ_ACCURACY)
        if (s.avgLoss() > c.maxAvgLoss) reasons.add(FailReason.DECISION_LOSS)
        if (c.notWorseThanOpponents && s.myPenalty > s.oppPenalty) reasons.add(FailReason.PENALTY)
        if (reasons.isNotEmpty()) return Verdict(false, 0, reasons)
        var stars = 1
        val lossOk = c.maxAvgLoss >= 1000.0 || s.avgLoss() <= c.maxAvgLoss * 0.6
        if (s.quizPercent() >= 90 && lossOk) stars = 2
        if (s.quizPercent() == 100 && s.mistakes == 0 && (c.maxAvgLoss >= 1000.0 || s.avgLoss() <= c.maxAvgLoss * 0.4)) stars = 3
        return Verdict(true, stars, reasons)
    }

    /** Skill score 0..100 from correct/total answers with a prior of 2 wrong answers (few answers -> low score). */
    fun skillScore(correct: Int, total: Int): Int = if (total <= 0) 0 else (correct * 100) / (total + 2)
}
