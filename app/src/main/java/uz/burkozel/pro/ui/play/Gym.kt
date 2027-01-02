package uz.burkozel.pro.ui.play

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import uz.burkozel.engine.Move
import uz.burkozel.engine.Question
import uz.burkozel.games.Board
import uz.burkozel.games.Brain
import uz.burkozel.games.Ishon
import uz.burkozel.games.Kind
import uz.burkozel.games.O108
import uz.burkozel.games.Pack
import uz.burkozel.games.Pirra
import uz.burkozel.games.Plain
import uz.burkozel.pro.GymSpec
import uz.burkozel.pro.GymType
import uz.burkozel.pro.R
import uz.burkozel.pro.data.Repository
import uz.burkozel.pro.ui.LocalApp
import uz.burkozel.pro.ui.board.BoardFeed
import uz.burkozel.pro.ui.board.BoardScene
import uz.burkozel.pro.ui.board.rememberBoard
import uz.burkozel.pro.ui.look.CardPicture
import uz.burkozel.pro.ui.look.Corners
import uz.burkozel.pro.ui.look.Words
import uz.burkozel.pro.ui.look.look
import uz.burkozel.pro.ui.parts.BigButton
import uz.burkozel.pro.ui.parts.Labels
import uz.burkozel.pro.ui.parts.Meter
import uz.burkozel.pro.ui.parts.Page
import uz.burkozel.pro.ui.parts.Pic
import uz.burkozel.pro.ui.parts.Stars
import uz.burkozel.pro.ui.parts.Tone
import uz.burkozel.pro.ui.parts.Waiting
import uz.burkozel.pro.ui.parts.rememberLabels
import uz.burkozel.pro.ui.table.Seat
import uz.burkozel.pro.ui.table.Snd
import java.util.Random

/** One question: moves to choose from, numbers, yes or no, or cards to be marked. */
class Exercise(
    val type: GymType, val board: Board?, val cards: List<Int> = emptyList(), val moves: List<Move> = emptyList(), val numbers: List<Int> = emptyList(),
    /** Indices of good answers; for marking cards see [mask]. */
    val right: Set<Int> = emptySet(), val mask: Long = 0L, val claim: Int = 0, val said: Int = 0, val card: Int = -1,
) {
    val marking get() = type == GymType.LEGAL
    val count get() = if (moves.isNotEmpty()) moves.size else if (numbers.isNotEmpty()) numbers.size else 2
}

object Exercises {
    fun make(s: GymSpec, rnd: Random): Exercise {
        while (true) one(s, rnd)?.let { return it }
    }

    private fun one(s: GymSpec, rnd: Random): Exercise? {
        if (s.type == GymType.PENALTY) {
            val lone = rnd.nextInt(4) == 0
            val cards = if (lone) listOf(Pack.card(rnd.nextInt(4), Pack.QUEEN)) else generateSequence { rnd.nextInt(36) }.distinct().take(2 + rnd.nextInt(3)).toList()
            val right = O108.penalty(cards.fold(0L) { a, c -> a or Pack.bit(c) })
            val all = (listOf(right) + generateSequence { right + rnd.nextInt(13) - 6 }.filter { it > 0 && it != right }.distinct().take(if (lone) 2 else 3) + if (lone) listOf(3) else emptyList()).shuffled(rnd)
            return Exercise(s.type, null, cards, numbers = all, right = setOf(all.indexOf(right)))
        }
        val r = s.rules
        val deck = IntArray(r.pack) { it }.also { Plain.shuffle(it, rnd) }
        val d = r.deal(deck, rnd.nextInt(r.n)) as Plain
        d.opening()
        val late = s.type == GymType.LATE
        val from = if (late) 12 else if (s.type == GymType.POSSIBLE) 1 else 2
        val steps = from + rnd.nextInt(if (late) 30 else 16)
        var k = 0
        while (!d.over && (k < steps || d.turn != 0)) {
            d.apply(d.copy().quick(rnd))
            if (++k > 120) return null
        }
        if (d.over || d.turn != 0) return null
        val b = d.look(0) as Board
        when (s.type) {
            GymType.LEGAL -> {
                val m = b.moves.fold(0L) { a, x -> a or x.mask } and b.hand
                return if (m == 0L || m == b.hand || Pack.count(b.hand) > 12 || r.kind == Kind.DURAK && b.table.isEmpty()) null else Exercise(s.type, b, mask = m)
            }
            GymType.POSSIBLE -> {
                val (claim, count) = b.info
                if (claim == 0) return null
                val mine = Pack.count(Pack.of(b.hand, claim))
                val can = mine + count <= 4
                // the interesting ones: I hold some of them myself
                if (mine == 0 && rnd.nextInt(4) > 0) return null
                return Exercise(s.type, b, right = setOf(if (can) 0 else 1), claim = claim, said = count)
            }
            GymType.CAPTURE -> {
                val c = Pack.list(b.hand).shuffled(rnd).firstOrNull { c -> b.moves.count { Pack.has(it.mask, c) && it.type == Pirra.TAKE } == 1 && Pack.count(b.moves.first { Pack.has(it.mask, c) }.mask) > 2 }
                    ?: Pack.list(b.hand).shuffled(rnd).firstOrNull { c -> b.moves.count { Pack.has(it.mask, c) && it.type == Pirra.TAKE } == 1 } ?: return null
                val table = b.table.map { it.card }
                if (table.size < 3) return null
                val good = b.moves.first { Pack.has(it.mask, c) }
                val wrong = generateSequence { table.shuffled(rnd).take(1 + rnd.nextInt(2)).fold(Pack.bit(c)) { a, x -> a or Pack.bit(x) } }.take(40).filter { it != good.mask }.distinct().take(2).toList()
                val all = (listOf(good) + wrong.map { Move(Pirra.TAKE, it) } + Move(Pirra.LAY, Pack.bit(c))).shuffled(rnd)
                return Exercise(s.type, b, moves = all, right = setOf(all.indexOf(good)), card = c)
            }
            else -> {
                val e = Brain(rnd).evaluate(d, 60, 500)
                if (e.moves.size < 2) return null
                val rank = e.ranking()
                // a question without a difference teaches nothing
                if (e.ev[rank[0]] - e.ev[rank.last()] < 2.5) return null
                val picked = (listOf(rank[0], rank.last()) + listOfNotNull(rank.getOrNull(1), rank.getOrNull(rank.size / 2))).distinct().take(4).shuffled(rnd)
                if (r.kind == Kind.ISHON && b.info[0] > 0 && picked.none { e.moves[it].type == Ishon.CALL }) return null
                return Exercise(s.type, b, moves = picked.map { e.moves[it] }, right = picked.indices.filter { e.ev[rank[0]] - e.ev[picked[it]] <= Question.BEST_MOVE_TOLERANCE }.toSet())
            }
        }
    }
}

data class GymUi(val index: Int = 0, val correct: Int = 0, val exercise: Exercise? = null, val marked: Long = 0L, /** -1 while there is no answer. */ val answer: Int = -1, val ok: Boolean? = null, val done: Boolean = false, val stars: Int = 0)

class GymViewModel(private val repo: Repository, private val stepId: String, val spec: GymSpec) : ViewModel() {
    private val rnd = Random(System.nanoTime())
    private val flow = MutableStateFlow(GymUi())
    val ui: StateFlow<GymUi> = flow

    init {
        next()
    }

    private fun next() {
        viewModelScope.launch {
            val e = withContext(Dispatchers.Default) { Exercises.make(spec, rnd) }
            flow.update { it.copy(exercise = e, marked = 0L, answer = -1, ok = null) }
        }
    }

    fun mark(c: Int) = flow.update { u -> if (u.ok == null && u.exercise?.board?.hand?.let { Pack.has(it, c) } == true) u.copy(marked = u.marked xor Pack.bit(c)) else u }

    fun answer(i: Int) {
        val e = flow.value.exercise ?: return
        if (flow.value.ok != null) return
        val ok = if (e.marking) flow.value.marked == e.mask else i in e.right
        flow.update { it.copy(answer = i, ok = ok, correct = it.correct + if (ok) 1 else 0) }
    }

    fun proceed() {
        val u = flow.value
        if (u.index + 1 < spec.count) {
            flow.update { it.copy(index = it.index + 1, exercise = null) }
            next()
            return
        }
        val passed = u.correct >= spec.need
        val stars = if (!passed) 0 else if (u.correct == spec.count) 3 else if (u.correct > spec.need) 2 else 1
        flow.update { it.copy(done = true, stars = stars) }
        viewModelScope.launch { repo.recordStep(stepId, passed, stars, u.correct * 100 / spec.count) }
    }

    fun restart() {
        flow.value = GymUi()
        next()
    }
}

@Composable
fun GymScreen(vm: GymViewModel, title: String, onBack: () -> Unit) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    val app = LocalApp.current
    val l = look
    val spec = vm.spec
    val labels = rememberLabels(spec.rules.n)
    LaunchedEffect(ui.ok) { ui.ok?.let { app.sounds.play(if (it) Snd.WIN else Snd.PLACE) } }
    Page(title, onBack) {
        if (ui.done) {
            val passed = ui.correct >= spec.need
            Column(Modifier.weight(1f).fillMaxWidth().padding(16.dp), Arrangement.spacedBy(12.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
                Text(stringResource(R.string.of_count, ui.correct, spec.count), color = l.pen, style = Words.pen.copy(fontSize = Words.hero.fontSize * 2, lineHeight = Words.hero.lineHeight * 2))
                if (passed) Stars(ui.stars, 44.dp)
                Text(if (passed) stringResource(R.string.step_passed) else stringResource(R.string.drill_failed, spec.need), color = if (passed) l.good else l.bad, style = Words.name, textAlign = TextAlign.Center)
            }
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                BigButton(stringResource(if (passed) R.string.go_on else R.string.retry), if (passed) onBack else vm::restart, Modifier.fillMaxWidth())
                BigButton(stringResource(if (passed) R.string.retry else R.string.back), if (passed) vm::restart else onBack, Modifier.fillMaxWidth(), Tone.SOFT)
            }
            return@Page
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 10.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Meter(ui.index.toFloat() / spec.count, Modifier.weight(1f))
            Text(stringResource(R.string.of_count, ui.index + 1, spec.count), color = l.inkSoft, style = Words.small)
        }
        val e = ui.exercise
        if (e == null) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) { Waiting(l.anorText, size = 12.dp) }
            return@Page
        }
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 10.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(question(e, labels), color = l.ink, style = Words.head)
            if (e.cards.isNotEmpty()) Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)) { for (c in e.cards) CardPicture(c, 72.dp, label = labels.speak(c)) }
            val b = e.board
            if (b != null) {
                val table = rememberBoard()
                val shown = if (e.marking) ui.marked else if (ui.ok != null && e.moves.isNotEmpty()) e.moves[e.right.first()].mask else if (e.card >= 0) Pack.bit(e.card) else 0L
                val high = (LocalConfiguration.current.screenHeightDp * 0.5f).coerceIn(300f, 460f)
                BoardScene(
                    BoardFeed(ui.index, b, emptyList()), table, labels, List(b.n) { Seat(labels.player(it, b.teams), bot = true) }, Modifier.fillMaxWidth().height(high.dp).clip(Corners.medium),
                    shown, if (e.marking && ui.ok != null) e.mask else 0L, onCard = if (e.marking && ui.ok == null) vm::mark else null,
                )
            }
        }
        Column(Modifier.padding(horizontal = 16.dp).padding(bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val ok = ui.ok
            if (ok != null) Row(Modifier.fillMaxWidth().clip(Corners.medium).background(if (ok) l.goodSoft else l.badSoft).padding(12.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
                Pic(if (ok) R.drawable.ic_check else R.drawable.ic_wrong, 24.dp, if (ok) l.good else l.bad)
                Text(explain(e, labels, ok), Modifier.weight(1f), l.ink, style = Words.strong)
            }
            if (e.marking) BigButton(stringResource(if (ok == null) R.string.answer_ok else R.string.next), { if (ok == null) vm.answer(0) else vm.proceed() }, Modifier.fillMaxWidth(), enabled = ok != null || ui.marked != 0L)
            else if (ok != null) BigButton(stringResource(R.string.next), vm::proceed, Modifier.fillMaxWidth())
            else for (i in 0 until e.count) Option(optionText(e, i, labels)) { vm.answer(i) }
        }
    }
}

@Composable
private fun question(e: Exercise, l: Labels): String = when (e.type) {
    GymType.LEGAL -> stringResource(if (e.board?.kind == Kind.DURAK && e.board.info[1] != 0) R.string.gq_throw else if (e.board?.kind == Kind.DURAK) R.string.gq_beat else R.string.gq_legal)
    GymType.PENALTY -> stringResource(R.string.gq_penalty)
    GymType.CAPTURE -> stringResource(R.string.gq_capture, l.card(e.card))
    GymType.POSSIBLE -> stringResource(R.string.gq_possible, e.said, l.value(e.claim))
    else -> stringResource(R.string.q_best_move)
}

@Composable
private fun optionText(e: Exercise, i: Int, l: Labels): String = when {
    e.numbers.isNotEmpty() -> e.numbers[i].toString()
    e.moves.isNotEmpty() && e.board != null -> playText(e.board, e.moves[i], l)
    else -> stringResource(if (i == 0) R.string.gq_can else R.string.gq_cannot)
}

@Composable
private fun explain(e: Exercise, l: Labels, ok: Boolean): String = when {
    e.type == GymType.POSSIBLE && e.board != null -> Pack.count(Pack.of(e.board.hand, e.claim)).let { m -> stringResource(if (m + e.said > 4) R.string.gx_over else R.string.gx_fits, m, e.said, l.value(e.claim)) }
    e.marking -> stringResource(if (ok) R.string.answer_correct else R.string.gx_marked)
    e.type == GymType.PENALTY -> stringResource(if (e.cards.size == 1) R.string.gx_lone else R.string.gx_penalty, e.numbers[e.right.first()])
    e.board != null && e.type != GymType.CAPTURE -> (if (ok) "" else stringResource(R.string.fb_better, optionText(e, e.right.first(), l)) + " ") + why(e.board, e.moves[e.right.first()])
    else -> if (ok) stringResource(R.string.answer_correct) else stringResource(R.string.answer_wrong, optionText(e, e.right.first(), l))
}

@Composable
fun Option(text: String, mark: Int = 0, onClick: (() -> Unit)?) {
    val l = look
    Box(
        Modifier.fillMaxWidth().heightIn(min = 50.dp).clip(Corners.medium).background(if (mark == 1) l.goodSoft else if (mark == 2) l.badSoft else l.card).border(1.5.dp, if (mark == 1) l.good else if (mark == 2) l.bad else l.line, Corners.medium)
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier).padding(horizontal = 14.dp, vertical = 9.dp),
        contentAlignment = Alignment.CenterStart,
    ) { Text(text, color = l.ink, style = Words.strong) }
}
