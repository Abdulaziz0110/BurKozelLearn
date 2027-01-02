package uz.burkozel.pro.ui.game

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import uz.burkozel.engine.Ai
import uz.burkozel.engine.Cards
import uz.burkozel.engine.Coach
import uz.burkozel.engine.Ev
import uz.burkozel.engine.Evaluation
import uz.burkozel.engine.Events
import uz.burkozel.engine.Game
import uz.burkozel.engine.Grader
import uz.burkozel.engine.Move
import uz.burkozel.engine.QType
import uz.burkozel.engine.Question
import uz.burkozel.engine.QuestionFactory
import uz.burkozel.engine.SessionStats
import uz.burkozel.engine.TableView
import uz.burkozel.engine.Verdict
import uz.burkozel.online.NumberedEv
import uz.burkozel.pro.GameSpec
import uz.burkozel.pro.data.Repository
import uz.burkozel.pro.data.SavedGame
import uz.burkozel.pro.data.SavedGames
import uz.burkozel.pro.ui.parts.Answer
import uz.burkozel.pro.ui.parts.AnswerResult
import uz.burkozel.pro.ui.parts.grade
import java.util.Random

data class HintUi(val move: Move, val ev: Double, val gap: Double, val beatPercent: Int, val tablePoints: Int, val samples: Int)

/** [at] is the number of the move in the round. */
data class FeedbackUi(val mine: Move, val best: Move, val loss: Double, val at: Int = 0, val canUndo: Boolean = false)

data class MistakeUi(val roundNo: Int, val mine: Move, val best: Move, val loss: Double)

data class RoundEndUi(
    val roundNo: Int,
    val sides: List<Int>,
    val points: List<Int>,
    val seenPoints: List<Int>,
    val penalties: List<Int>,
    val totals: List<Int>,
    val buraPlayer: Int,
    val sessionDone: Boolean,
    val verdict: Verdict?,
    val kozel: Int,
    val decisions: Int,
    val mistakes: Int,
    val avgLoss: Double,
    val quizCorrect: Int,
    val quizTotal: Int,
    val mistakeList: List<MistakeUi>,
)

data class GameUi(
    val view: TableView? = null,
    val teams: Boolean = false,
    /** Another number means another table: nothing of the old picture is left. */
    val table: Int = 0,
    /** What has happened at the table, for showing it with movement. */
    val events: List<NumberedEv> = emptyList(),
    val selected: Long = 0L,
    val highlight: Long = 0L,
    val tracker: Coach.Tracker? = null,
    val showScore: Boolean = false,
    val showTracker: Boolean = false,
    val myTurn: Boolean = false,
    val canLead: Boolean = false,
    val canBeat: Boolean = false,
    val canDown: Boolean = false,
    /** An answer is in the hand, so it has to be given. */
    val mustBeat: Boolean = false,
    val canSwap: Boolean = false,
    val canBura: Boolean = false,
    val hintsAllowed: Boolean = false,
    val hint: HintUi? = null,
    val hintLoading: Boolean = false,
    val feedback: FeedbackUi? = null,
    val question: Question? = null,
    val answer: AnswerResult? = null,
    val roundEnd: RoundEndUi? = null,
    val roundNo: Int = 0,
    val rounds: Int = 0,
    val sides: List<Int> = emptyList(),
    val totals: List<Int> = emptyList(),
    val thinking: Boolean = false,
    val saving: Boolean = false,
)

/** [specFor] gives the rules of a free game that has been left: another number of players may be chosen on the first page now. */
class GameViewModel(
    private val repo: Repository,
    private val saved: SavedGames,
    private val stepId: String?,
    private var spec: GameSpec,
    private val specFor: (SavedGame) -> GameSpec = { spec },
) : ViewModel() {
    private val rnd = Random(System.nanoTime())
    private var game = Game(spec.players, spec.teams, spec.aids.buriedVisible, rnd.nextLong())
    private var stats = SessionStats()
    private val totals = IntArray(4)
    private var sides: List<Int> = sidesOf(spec)
    private val saveId = stepId ?: SavedGames.FREE
    private var deck = IntArray(36) { it }
    private var first = 0
    private val moves = ArrayList<Move>()
    private var table = System.identityHashCode(this)
    /** Number of my last move in this round, -1 before the first one. */
    private var lastMine = -1
    /** I have moved in this game: from now on it is worth keeping. */
    private var touched = false
    private var roundNo = 0
    private var version = 0
    private var botJob: Job? = null
    private var evalJob: Deferred<Evaluation>? = null
    private var evalVersion = -1
    private val pending = ArrayList<Job>()
    private val mistakes = ArrayList<MistakeUi>()
    private var userTurns = 0

    private var selected = 0L
    private var highlight = 0L
    private var hint: HintUi? = null
    private var hintLoading = false
    private var feedback: FeedbackUi? = null
    private val events = ArrayList<NumberedEv>()
    private var nextEvent = 0
    private var question: Question? = null
    private var answer: AnswerResult? = null
    private var roundEnd: RoundEndUi? = null
    private var thinking = false
    private var saving = false

    private val _ui = MutableStateFlow(GameUi())
    val ui: StateFlow<GameUi> = _ui.asStateFlow()

    init {
        viewModelScope.launch {
            val g = saved.load(saveId)
            if (g == null || !goOn(g)) newRound()
        }
    }

    private fun sidesOf(s: GameSpec) = if (s.teams) listOf(0, 1) else (0 until s.players).toList()

    // ------------------------------------------------------------------ leaving and coming back
    /** Brings back the table that has been left. False when it does not fit the rules any more. */
    private fun goOn(g: SavedGame): Boolean {
        val s = specFor(g)
        if (s.players != g.players || s.teams != g.teams) return false
        spec = s
        sides = sidesOf(s)
        game = Game(s.players, s.teams, s.aids.buriedVisible, rnd.nextLong())
        deck = g.deck
        first = g.first
        // moves from before the rule "who can beat has to": the same cards are dealt again
        if (!replay(g.moves)) replay(emptyList())
        roundNo = g.round
        for (i in totals.indices) totals[i] = g.totals[i]
        stats = g.stats
        mistakes.addAll(g.mistakes)
        userTurns = g.userTurns
        touched = true
        publish()
        proceed()
        return true
    }

    /** Deals the same cards again and repeats the moves. */
    private fun replay(list: List<Move>): Boolean {
        game.deal(deck, first)
        moves.clear()
        for (m in list) {
            if (!game.play(m)) return false
            moves.add(m)
        }
        events.clear()
        nextEvent = 0
        lastMine = -1
        table++
        version++
        selected = 0L
        highlight = 0L
        hint = null
        hintLoading = false
        feedback = null
        question = null
        answer = null
        thinking = false
        return true
    }

    /** Written after every change, so the game is never lost; one that has not been touched yet is not worth it. */
    private fun store() {
        if (touched) saved.save(
            saveId, SavedGame(spec.players, spec.teams, spec.botLevel, roundNo, first, totals.toList(), stats.copy(), mistakes.toList(), userTurns, deck, moves.toList()),
        )
    }

    /** Takes back my last move and everything after it: a mistake is a good moment to try again. */
    fun undo() {
        val f = feedback ?: return
        if (!f.canUndo || roundEnd != null || game.round.over || f.at >= moves.size) return
        botJob?.cancel()
        replay(moves.subList(0, f.at).toList())
        store()
        publish()
        proceed()
    }

    // ------------------------------------------------------------------ flow
    private fun newRound() {
        roundNo++
        first = (roundNo - 1) % spec.players
        deck = IntArray(36) { it }
        for (i in 35 downTo 1) {
            val j = rnd.nextInt(i + 1)
            deck[i] = deck[j].also { deck[j] = deck[i] }
        }
        game.deal(deck, first)
        moves.clear()
        selected = 0L
        highlight = 0L
        hint = null
        feedback = null
        question = null
        answer = null
        roundEnd = null
        note(listOf(Events.deal(game.round, 0)))
        version++
        store()
        publish()
        proceed()
    }

    private fun note(list: List<Ev>) {
        for (e in list) events.add(NumberedEv(nextEvent++, e))
        while (events.size > 40) events.removeAt(0)
    }

    private fun proceed() {
        val r = game.round
        if (r.over) {
            endRound()
            return
        }
        if (r.turn != 0) scheduleBot() else startUserTurn()
    }

    private fun scheduleBot() {
        val r = game.round
        val v = version
        val copy = r.copy()
        val seed = rnd.nextLong()
        val pause = if (!r.trickActive && r.lastWinner >= 0) 1400L else 700L
        thinking = true
        publish()
        botJob = viewModelScope.launch {
            val start = System.currentTimeMillis()
            val m = withContext(Dispatchers.Default) { Game.chooseBotMove(copy, spec.botLevel, seed) }
            val spent = System.currentTimeMillis() - start
            if (spent < pause) delay(pause - spent)
            if (v != version) return@launch
            thinking = false
            applyMove(m)
        }
    }

    private fun applyMove(m: Move) {
        val p = game.round.turn
        if (!Ai.isLegal(game.round, p, m)) return
        val seen = Events.apply(game.round.copy(), m)[0]
        if (!game.play(m)) return
        moves.add(m)
        note(seen)
        if (p == 0) {
            selected = 0L
            highlight = 0L
            hint = null
            hintLoading = false
        }
        version++
        store()
        publish()
        proceed()
    }

    private fun startUserTurn() {
        val r = game.round
        thinking = false
        if (evalVersion != version) {
            val copy = r.copy()
            val seed = rnd.nextLong()
            evalJob = viewModelScope.async(Dispatchers.Default) { Ai(Random(seed)).evaluate(copy, 30, 1300) }
            evalVersion = version
        }
        userTurns++
        maybeAskQuestion()
        publish()
    }

    private fun maybeAskQuestion() {
        if (question != null || spec.quizRate <= 0 || spec.quizTypes.isEmpty()) return
        if (userTurns < 2) return
        val r = game.round
        // keep pace with the minimum: at least one question per 3 decisions until the minimum is reached
        val behind = stats.quizTotal < spec.minQuestions && stats.quizTotal * 3 < stats.decisions
        val rate = if (behind) 100 else spec.quizRate
        if (rnd.nextInt(100) >= rate) return
        val types = spec.quizTypes.filter { it != QType.BEST_MOVE && QuestionFactory.applicable(it, r, 0) }
        if (types.isEmpty()) return
        val q = QuestionFactory.make(types[rnd.nextInt(types.size)], r, 0, rnd) ?: return
        question = q
        answer = null
    }

    private fun endRound() {
        val r = game.round
        val done = ArrayList(pending)
        pending.clear()
        saving = true
        publish()
        viewModelScope.launch {
            done.joinAll()
            val pens = sides.map { r.penalty(it) }
            for (i in sides.indices) totals[sides[i]] += pens[i]
            stats.rounds++
            stats.myPenalty += pens[0]
            val opp = pens.drop(1)
            if (opp.isNotEmpty()) stats.oppPenalty += (opp.sum() + opp.size / 2) / opp.size
            val sessionDone = if (spec.rounds > 0) roundNo >= spec.rounds else sides.any { totals[it] >= 12 }
            // short rounds (for example an early Bura) leave few chances to ask: never demand more than one question per 3 decisions
            val crit = spec.criteria.copy(minQuestions = minOf(spec.minQuestions, stats.decisions / 3))
            val verdict = if (sessionDone && stepId != null) Grader.judge(stats, crit) else null
            var kozel = -1
            if (sessionDone && spec.rounds <= 0) {
                kozel = sides.maxByOrNull { totals[it] } ?: -1
            }
            roundEnd = RoundEndUi(
                roundNo = roundNo,
                sides = sides,
                points = sides.map { r.sidePoints(it) },
                seenPoints = sides.map { r.visibleSidePoints(0, it) },
                penalties = pens,
                totals = sides.map { totals[it] },
                buraPlayer = r.buraPlayer,
                sessionDone = sessionDone,
                verdict = verdict,
                kozel = kozel,
                decisions = stats.decisions,
                mistakes = stats.mistakes,
                avgLoss = stats.avgLoss(),
                quizCorrect = stats.quizCorrect,
                quizTotal = stats.quizTotal,
                mistakeList = mistakes.filter { it.roundNo == roundNo }.sortedByDescending { it.loss }.take(5),
            )
            if (sessionDone) {
                saved.drop(saveId)
                val id = stepId ?: "free"
                repo.recordGame(id, spec.players, stats, verdict?.passed ?: true, System.currentTimeMillis())
                if (stepId != null && verdict != null) repo.recordStep(stepId, verdict.passed, verdict.stars, stats.quizPercent())
            }
            saving = false
            publish()
        }
    }

    // ------------------------------------------------------------------ user actions
    fun toggle(c: Int) {
        val r = game.round
        if (r.turn != 0 || r.over || question != null || !Cards.has(r.hand[0], c)) return
        selected = selected xor Cards.bit(c)
        publish()
    }

    fun lead() = userMove(Move(Move.LEAD, selected))
    fun beat() = userMove(Move(Move.UP, selected))
    fun throwDown() = userMove(Move(Move.DOWN, selected))
    fun swap() = userMove(Move(Move.SWAP, 0L))
    fun bura() = userMove(Move(Move.BURA, 0L))

    private fun userMove(m: Move) {
        val r = game.round
        if (r.turn != 0 || r.over || question != null || !Ai.isLegal(r, 0, m)) return
        val ev = evalJob
        val fresh = evalVersion == version
        val round = roundNo
        val at = moves.size
        lastMine = at
        touched = true
        feedback = null
        applyMove(m)
        if (ev != null && fresh) {
            val job = viewModelScope.launch {
                val e = ev.await()
                val loss = e.loss(m)
                stats.addDecision(loss)
                if (loss > Question.BEST_MOVE_TOLERANCE) mistakes.add(MistakeUi(round, m, e.best, loss))
                store()
                // a newer move has its own remark
                if (spec.aids.feedback && round == roundNo && at == lastMine) {
                    feedback = FeedbackUi(m, e.best, loss, at, stepId == null && loss > Question.BEST_MOVE_TOLERANCE && !game.round.over)
                    publish()
                }
            }
            pending.add(job)
        }
    }

    fun requestHint() {
        if (!spec.aids.hints) return
        val r = game.round
        if (r.turn != 0 || r.over) return
        val ev = evalJob ?: return
        val v = version
        val copy = r.copy()
        val seed = rnd.nextLong()
        hintLoading = true
        publish()
        viewModelScope.launch {
            val e = ev.await()
            val best = e.best
            val beat = if (best.type == Move.LEAD) {
                withContext(Dispatchers.Default) { Ai(Random(seed)).beatProbabilityAny(copy, 0, best.mask, 300) }
            } else {
                -1.0
            }
            hintLoading = false
            if (v != version) {
                publish()
                return@launch
            }
            val sorted = e.ev.sortedDescending()
            val gap = if (sorted.size > 1) sorted[0] - sorted[1] else 0.0
            hint = HintUi(best, e.bestEv, gap, if (beat < 0) -1 else (beat * 100 + 0.5).toInt(), copy.tablePoints(), e.samples)
            highlight = best.mask
            publish()
        }
    }

    fun answerQuestion(a: Answer) {
        val q = question ?: return
        if (answer != null) return
        val ok = grade(q, a)
        stats.addAnswer(ok)
        store()
        answer = AnswerResult(ok, a)
        viewModelScope.launch { repo.recordAnswer(q.type, ok) }
        publish()
    }

    fun closeQuestion() {
        if (answer == null) return
        question = null
        answer = null
        publish()
    }

    fun dismissFeedback() {
        feedback = null
        publish()
    }

    fun dismissHint() {
        hint = null
        publish()
    }

    fun nextRound() {
        val end = roundEnd ?: return
        if (end.sessionDone) return
        newRound()
    }

    fun restartSession() {
        botJob?.cancel()
        saved.drop(saveId)
        touched = false
        stats = SessionStats()
        for (i in totals.indices) totals[i] = 0
        mistakes.clear()
        pending.forEach { it.cancel() }
        pending.clear()
        roundNo = 0
        userTurns = 0
        newRound()
    }

    // ------------------------------------------------------------------ state
    private fun publish() {
        val r = game.round
        val myTurn = r.turn == 0 && !r.over && roundEnd == null
        val free = myTurn && question == null
        val needTracker = spec.aids.showScore || spec.aids.showTracker
        _ui.value = GameUi(
            view = TableView.of(r, 0),
            teams = spec.teams,
            table = table,
            events = ArrayList(events),
            selected = selected,
            highlight = highlight,
            tracker = if (needTracker) Coach.tracker(r, 0) else null,
            showScore = spec.aids.showScore,
            showTracker = spec.aids.showTracker,
            myTurn = myTurn,
            canLead = free && !r.trickActive && r.isLegalLead(0, selected),
            canBeat = free && r.trickActive && r.isLegalResponse(0, selected, true),
            canDown = free && r.trickActive && r.isLegalResponse(0, selected, false),
            mustBeat = myTurn && r.trickActive && !r.mayThrow(0),
            canSwap = free && r.canSwap(0),
            canBura = free && r.canDeclareBura(0),
            hintsAllowed = spec.aids.hints,
            hint = hint,
            hintLoading = hintLoading,
            feedback = feedback,
            question = question,
            answer = answer,
            roundEnd = roundEnd,
            roundNo = roundNo,
            rounds = spec.rounds,
            sides = sides,
            totals = sides.map { totals[it] },
            thinking = thinking,
            saving = saving,
        )
    }
}
