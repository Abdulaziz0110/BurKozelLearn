package uz.burkozel.pro.ui.drill

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import uz.burkozel.engine.Ai
import uz.burkozel.engine.Coach
import uz.burkozel.engine.Grader
import uz.burkozel.engine.QType
import uz.burkozel.engine.Question
import uz.burkozel.engine.QuestionFactory
import uz.burkozel.engine.Scenarios
import uz.burkozel.engine.TrickLog
import uz.burkozel.pro.Curriculum
import uz.burkozel.pro.DrillSpec
import uz.burkozel.pro.data.Repository
import uz.burkozel.pro.ui.Answer
import uz.burkozel.pro.ui.AnswerResult
import uz.burkozel.pro.ui.BoardUi
import uz.burkozel.pro.ui.boardOf
import uz.burkozel.pro.ui.grade
import java.util.Random

enum class DrillPhase { LOADING, FLASH, QUESTION, DONE }

data class FlashUi(val pos: Int, val count: Int, val item: TrickLog, val n: Int, val teams: Boolean)

data class DrillUi(
    val phase: DrillPhase = DrillPhase.LOADING,
    val index: Int = 0,
    val total: Int = 0,
    val correct: Int = 0,
    val need: Int = 0,
    val flash: FlashUi? = null,
    val board: BoardUi? = null,
    val tracker: Coach.Tracker? = null,
    val question: Question? = null,
    val result: AnswerResult? = null,
    val passed: Boolean = false,
    val stars: Int = 0,
    val scored: Boolean = true,
)

class DrillViewModel(
    private val repo: Repository,
    private val stepId: String?,
    private val fixedSpec: DrillSpec?,
) : ViewModel() {
    private val rnd = Random(System.nanoTime())
    private val _ui = MutableStateFlow(DrillUi())
    val ui: StateFlow<DrillUi> = _ui.asStateFlow()
    private var spec: DrillSpec? = fixedSpec
    private var flashJob: Job? = null
    private var skip = false

    init {
        viewModelScope.launch {
            val s = fixedSpec ?: Curriculum.daily(weakestSkills())
            spec = s
            _ui.value = DrillUi(total = s.count, need = s.need, scored = stepId != null)
            next()
        }
    }

    private suspend fun weakestSkills(): List<QType> {
        val stats = repo.skillList().associateBy { it.skill }
        return Curriculum.trainable
            .sortedBy { t -> stats[t.name]?.let { Grader.skillScore(it.correct, it.total) } ?: 0 }
            .take(3)
    }

    private fun needsHistory(type: QType, s: DrillSpec): Boolean = when (type) {
        QType.POINTS_OF_SET, QType.BEATS, QType.HIDDEN_RECEIVER -> false
        QType.OPP_TRUMP_PROB, QType.LEAD_BEAT_PROB, QType.TRUMP_STAY, QType.BEST_MOVE -> s.memory
        else -> true
    }

    private fun next() {
        val s = spec ?: return
        val cur = _ui.value
        if (cur.index >= s.count) {
            finish()
            return
        }
        _ui.update { it.copy(phase = DrillPhase.LOADING, question = null, result = null, flash = null, board = null, tracker = null) }
        viewModelScope.launch {
            val type = s.types[rnd.nextInt(s.types.size)]
            val made = withContext(Dispatchers.Default) { build(type, s) }
            if (made == null) {
                // could not build this type (rare): try another one
                next()
                return@launch
            }
            val (q, game) = made
            if (game == null) {
                _ui.update { it.copy(phase = DrillPhase.QUESTION, question = q) }
                return@launch
            }
            val r = game.round
            val board = boardOf(r, showLastTrick = !needsHistory(type, s))
            val showTracker = !needsHistory(type, s) && type != QType.HIDDEN_RECEIVER
            val tracker = if (showTracker) Coach.tracker(r, 0) else null
            if (needsHistory(type, s) && game.log.isNotEmpty()) {
                skip = false
                flashJob = viewModelScope.launch {
                    for (i in game.log.indices) {
                        _ui.update { it.copy(phase = DrillPhase.FLASH, flash = FlashUi(i, game.log.size, game.log[i], r.n, r.teams)) }
                        var waited = 0L
                        while (waited < s.flashMs && !skip) {
                            delay(50)
                            waited += 50
                        }
                        skip = false
                    }
                    _ui.update { it.copy(phase = DrillPhase.QUESTION, flash = null, board = board, tracker = tracker, question = q) }
                }
            } else {
                _ui.update { it.copy(phase = DrillPhase.QUESTION, board = board, tracker = tracker, question = q) }
            }
        }
    }

    /** Builds a question (and its game when it needs one). Runs off the main thread. */
    private fun build(type: QType, s: DrillSpec): Pair<Question, uz.burkozel.engine.Game?>? {
        if (type == QType.POINTS_OF_SET || type == QType.BEATS) return Pair(QuestionFactory.basic(type, rnd), null)
        repeat(40) {
            val tricks = s.minTricks + rnd.nextInt(maxOf(1, s.maxTricks - s.minTricks + 1))
            val game = if (s.endgame) Scenarios.endgame(rnd, s.players) else Scenarios.play(rnd, s.players, false, tricks)
            val r = game.round
            if (r.over) return@repeat
            val ev = if (type == QType.BEST_MOVE) Ai(Random(rnd.nextLong())).evaluate(r.copy(), 60, 1200) else null
            val q = QuestionFactory.make(type, r, 0, rnd, ev)
            if (q != null) return Pair(q, game)
        }
        return null
    }

    fun skipFlash() {
        skip = true
    }

    fun answer(a: Answer) {
        val q = _ui.value.question ?: return
        if (_ui.value.result != null) return
        val ok = grade(q, a)
        _ui.update { it.copy(result = AnswerResult(ok, a), correct = it.correct + if (ok) 1 else 0) }
        viewModelScope.launch { repo.recordAnswer(q.type, ok) }
    }

    fun proceed() {
        _ui.update { it.copy(index = it.index + 1) }
        next()
    }

    private fun finish() {
        val s = spec ?: return
        val c = _ui.value.correct
        val passed = c >= s.need
        val stars = when {
            !passed -> 0
            c == s.count -> 3
            c >= s.need + (s.count - s.need + 1) / 2 -> 2
            else -> 1
        }
        _ui.update { it.copy(phase = DrillPhase.DONE, passed = passed, stars = stars, question = null) }
        val id = stepId ?: return
        viewModelScope.launch { repo.recordStep(id, passed, stars, c * 100 / maxOf(1, s.count)) }
    }

    fun restart() {
        flashJob?.cancel()
        val s = spec ?: return
        _ui.value = DrillUi(total = s.count, need = s.need, scored = stepId != null)
        next()
    }
}
