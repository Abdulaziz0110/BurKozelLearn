package uz.burkozel.pro.ui.play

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
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import uz.burkozel.engine.Evaluation
import uz.burkozel.engine.Move
import uz.burkozel.engine.Question
import uz.burkozel.engine.SessionStats
import uz.burkozel.games.Act
import uz.burkozel.games.Board
import uz.burkozel.games.Brain
import uz.burkozel.games.Deal
import uz.burkozel.games.Pack
import uz.burkozel.games.Plain
import uz.burkozel.games.Rules
import uz.burkozel.online.NumberedEv
import uz.burkozel.pro.data.Repository
import uz.burkozel.pro.data.SavedPlay
import uz.burkozel.pro.data.SavedPlays
import java.util.Random

/** A game with bots. [rounds] = 0 plays to the end of the whole game; [win] = a lesson that asks for a victory. */
data class PlaySpec(val rules: Rules, val level: Int, val hints: Boolean, val feedback: Boolean, val rounds: Int = 0, val win: Boolean = false)

data class PlayHint(val move: Move, val gap: Double)
data class PlayRemark(val mine: Move, val best: Move, val loss: Double, val at: Int, val canUndo: Boolean)

/** End of a round; sides are counted from mine. [loser] and [winner] = -1 while the game goes on. */
data class PlayEnd(val round: Int, val gains: List<Int>, val points: List<Int>, val totals: List<Int>, val loser: Int, val winner: Int, val done: Boolean, val passed: Boolean, val decisions: Int, val mistakes: Int, /** Stars of a step of the course, -1 in a free game. */ val stars: Int = -1)

data class PlayUi(
    val board: Board? = null, val table: Int = 0, val events: List<NumberedEv> = emptyList(), val totals: List<Int> = emptyList(), val round: Int = 0, val thinking: Boolean = false,
    val hint: PlayHint? = null, val hintLoading: Boolean = false, val remark: PlayRemark? = null, /** The board of my last move, to put the remark into words. */ val before: Board? = null, val end: PlayEnd? = null, val hints: Boolean = false,
)

/** Plays any of the common games with bots. */
class PlayViewModel(private val repo: Repository, private val saved: SavedPlays, private val stepId: String?, private var spec: PlaySpec) : ViewModel() {
    private val rnd = Random(System.nanoTime())
    private val saveId = spec.rules.kind.name
    private var deal: Deal? = null
    private var deck = IntArray(0)
    private var first = 0
    private val moves = ArrayList<Move>()
    private val totals = IntArray(4)
    private var round = 0
    private var table = System.identityHashCode(this)
    private val events = ArrayList<NumberedEv>()
    private var nextEvent = 0
    private var version = 0
    private var touched = false
    private var job: Job? = null
    private var thought: Deferred<Evaluation>? = null
    private var decisions = 0
    private var mistakes = 0
    private val flow = MutableStateFlow(PlayUi())
    val ui: StateFlow<PlayUi> = flow.asStateFlow()

    init {
        viewModelScope.launch {
            val g = if (stepId == null) saved.load(saveId) else null
            if (g == null || g.rules.kind != spec.rules.kind || !goOn(g)) newRound()
        }
    }

    private fun goOn(g: SavedPlay): Boolean {
        spec = spec.copy(rules = g.rules, level = g.level)
        deck = g.deck
        first = g.first
        round = g.round
        for (i in totals.indices) totals[i] = g.totals[i]
        decisions = g.decisions
        mistakes = g.mistakes
        touched = true
        if (!replay(g.moves)) replay(emptyList())
        publish()
        proceed()
        return true
    }

    private fun replay(list: List<Move>): Boolean {
        val d = spec.rules.deal(deck, first)
        d.opening()
        moves.clear()
        deal = d
        events.clear()
        nextEvent = 0
        table++
        version++
        flow.value = flow.value.copy(hint = null, hintLoading = false, remark = null, end = null)
        for (m in list) {
            if (d.over || !d.legal(m)) return false
            d.apply(m)
            moves.add(m)
        }
        return true
    }

    private fun store() {
        if (touched && stepId == null) saved.save(saveId, SavedPlay(spec.rules, spec.level, round, first, totals.toList(), decisions, mistakes, deck, moves.toList()))
    }

    private fun newRound() {
        round++
        first = (round - 1) % spec.rules.n
        deck = IntArray(spec.rules.pack) { it }
        Plain.shuffle(deck, rnd)
        val d = spec.rules.deal(deck, first)
        deal = d
        moves.clear()
        note(d.opening()[0])
        version++
        flow.value = flow.value.copy(hint = null, hintLoading = false, remark = null, end = null)
        store()
        publish()
        proceed()
    }

    private fun note(list: List<Act>) {
        for (e in list) events.add(NumberedEv(nextEvent++, e))
        while (events.size > 40) events.removeAt(0)
    }

    private fun publish(thinking: Boolean = flow.value.thinking) {
        val d = deal ?: return
        flow.value = flow.value.copy(
            board = d.look(0) as Board, table = table, events = ArrayList(events), totals = totals.take(spec.rules.sides), round = round, thinking = thinking, hints = spec.hints,
        )
    }

    private fun proceed() {
        val d = deal ?: return
        if (d.over) {
            finish(d)
            return
        }
        val v = version
        val copy = d.copy()
        val seed = rnd.nextLong()
        if (d.turn == 0) {
            thought = viewModelScope.async(Dispatchers.Default) { Brain(Random(seed)).evaluate(copy, 24, 900) }
            publish(false)
            return
        }
        publish(true)
        job = viewModelScope.launch {
            val start = System.currentTimeMillis()
            val m = withContext(Dispatchers.Default) { Brain.choose(copy, spec.level, seed) }
            val spent = System.currentTimeMillis() - start
            if (spent < PAUSE) delay(PAUSE - spent)
            if (v == version) make(m)
        }
    }

    private fun make(m: Move) {
        val d = deal ?: return
        if (d.over || !d.legal(m)) return
        note(d.play(m)[0])
        moves.add(m)
        version++
        flow.value = flow.value.copy(hint = null, hintLoading = false)
        store()
        publish()
        proceed()
    }

    fun play(m: Move) {
        val d = deal ?: return
        if (d.turn != 0 || d.over || !d.legal(m)) return
        val job = thought
        val at = moves.size
        val rn = round
        val before = d.look(0) as Board
        val choice = d.moves().size > 1
        touched = true
        flow.value = flow.value.copy(remark = null)
        make(m)
        if (job != null && choice) viewModelScope.launch {
            val e = job.await()
            // a lie with other cards than the coach has looked at can not be judged
            if (e.indexOf(m) < 0) return@launch
            val loss = e.loss(m)
            decisions++
            if (loss > Question.BEST_MOVE_TOLERANCE) mistakes++
            store()
            if (spec.feedback && rn == round && moves.size >= at && flow.value.end == null) {
                flow.value = flow.value.copy(remark = PlayRemark(m, e.best, loss, at, loss > Question.BEST_MOVE_TOLERANCE), before = before)
            }
        }
    }

    fun hint() {
        val d = deal ?: return
        if (!spec.hints || d.turn != 0 || d.over) return
        val job = thought ?: return
        val v = version
        flow.value = flow.value.copy(hintLoading = true)
        viewModelScope.launch {
            val e = job.await()
            if (v != version) return@launch
            val s = e.ev.sortedDescending()
            flow.value = flow.value.copy(hint = if (e.moves.isEmpty()) null else PlayHint(e.best, if (s.size > 1) s[0] - s[1] else 0.0), hintLoading = false)
        }
    }

    fun closeHint() {
        flow.value = flow.value.copy(hint = null)
    }

    fun closeRemark() {
        flow.value = flow.value.copy(remark = null)
    }

    /** Takes back my move and everything after it. */
    fun undo() {
        val r = flow.value.remark ?: return
        if (!r.canUndo || deal?.over != false || r.at >= moves.size) return
        job?.cancel()
        replay(moves.subList(0, r.at).toList())
        store()
        publish()
        proceed()
    }

    private fun finish(d: Deal) {
        val r = spec.rules
        r.add(totals, d)
        val over = r.finished(totals)
        val done = if (spec.rounds > 0) round >= spec.rounds || over else over
        val loser = if (done) r.loser(totals) else -1
        val winner = if (done) r.winner(totals) else -1
        val passed = !spec.win || winner == 0 || r.n > 2 && loser != 0
        val stars = if (!passed) 0 else if (mistakes == 0) 3 else if (mistakes * 4 <= decisions) 2 else 1
        publish(false)
        flow.value = flow.value.copy(
            remark = null,
            end = PlayEnd(round, List(r.sides) { d.gain(it) }, List(r.sides) { d.points(it) }, totals.take(r.sides), loser, winner, done, passed, decisions, mistakes, if (stepId != null && done) stars else -1),
        )
        if (done) {
            if (stepId == null) saved.drop(saveId)
            touched = false
            val s = SessionStats()
            s.rounds = round
            s.decisions = decisions
            s.mistakes = mistakes
            s.myPenalty = totals[0]
            s.oppPenalty = totals.take(r.sides).drop(1).let { if (r.good) it.max() else it.min() }
            viewModelScope.launch {
                repo.recordGame("$GAME${r.kind.name}", r.n, s, loser != 0, System.currentTimeMillis())
                if (stepId != null) repo.recordStep(stepId, passed, stars, 100)
            }
        } else if (touched && stepId == null) {
            // left here, the game goes on with the next round
            val next = IntArray(r.pack) { it }.also { Plain.shuffle(it, rnd) }
            saved.save(saveId, SavedPlay(r, spec.level, round + 1, round % r.n, totals.toList(), decisions, mistakes, next, emptyList()))
        }
    }

    fun nextRound() {
        if (flow.value.end?.done == false) newRound()
    }

    fun again() {
        job?.cancel()
        if (stepId == null) saved.drop(saveId)
        touched = false
        totals.fill(0)
        round = 0
        decisions = 0
        mistakes = 0
        newRound()
    }

    companion object {
        const val PAUSE = 750L

        /** Beginning of the name under which a finished game is remembered. */
        const val GAME = "play-"
    }
}
