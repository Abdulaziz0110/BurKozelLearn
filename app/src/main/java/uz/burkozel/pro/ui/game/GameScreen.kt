package uz.burkozel.pro.ui.game

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay
import uz.burkozel.engine.FailReason
import uz.burkozel.pro.R
import uz.burkozel.pro.ui.LocalApp
import uz.burkozel.pro.ui.look.Corners
import uz.burkozel.pro.ui.look.Velvet
import uz.burkozel.pro.ui.look.Words
import uz.burkozel.pro.ui.look.look
import uz.burkozel.pro.ui.parts.AnswerPad
import uz.burkozel.pro.ui.parts.BigButton
import uz.burkozel.pro.ui.parts.BottomSheet
import uz.burkozel.pro.ui.parts.CountingView
import uz.burkozel.pro.ui.parts.Divider
import uz.burkozel.pro.ui.parts.Head
import uz.burkozel.pro.ui.parts.Labels
import uz.burkozel.pro.ui.parts.Pic
import uz.burkozel.pro.ui.parts.QuestionText
import uz.burkozel.pro.ui.parts.RoundIcon
import uz.burkozel.pro.ui.parts.RoundPage
import uz.burkozel.pro.ui.parts.Side
import uz.burkozel.pro.ui.parts.Slip
import uz.burkozel.pro.ui.parts.Stars
import uz.burkozel.pro.ui.parts.Tone
import uz.burkozel.pro.ui.parts.fmt1
import uz.burkozel.pro.ui.parts.moveText
import uz.burkozel.pro.ui.parts.rememberLabels
import uz.burkozel.pro.ui.table.Seat
import uz.burkozel.pro.ui.table.Snd
import uz.burkozel.pro.ui.table.TableFeed
import uz.burkozel.pro.ui.table.TableScene
import uz.burkozel.pro.ui.table.rememberTable

@Composable
fun GameScreen(vm: GameViewModel, onBack: () -> Unit) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    val app = LocalApp.current
    val view = ui.view ?: return
    val labels = rememberLabels(view.n)
    val teams = vm.teams
    val table = rememberTable()
    var counting by rememberSaveable { mutableStateOf(false) }
    var leaving by rememberSaveable { mutableStateOf(false) }
    DisposableEffect(Unit) {
        app.inGame = true
        onDispose { app.inGame = false }
    }
    val end = ui.roundEnd
    val showEnd = end != null && table.idle
    BackHandler(enabled = !showEnd) { leaving = true }
    val myTurn = ui.myTurn && table.idle && ui.question == null

    fun move(f: () -> Unit) {
        if (table.idle) f()
    }

    TableScreen(
        sides = ui.sides.mapIndexed { i, s -> Side(labels.side(s, teams), ui.totals[i] - (if (end != null && !showEnd) end.penalties[i] else 0)) },
        onExit = { if (showEnd) onBack() else leaving = true },
        actions = {
            if (ui.showScore || ui.showTracker) RoundIcon(R.drawable.ic_eye, stringResource(R.string.action_count), { counting = true }, tint = Velvet.text)
            if (ui.hintsAllowed) RoundIcon(R.drawable.ic_bulb, stringResource(R.string.action_hint), vm::requestHint, tint = look.saffron, enabled = myTurn && !ui.hintLoading)
            if (!ui.hintsAllowed && !ui.showScore && !ui.showTracker) Box(Modifier.padding(end = 6.dp))
        },
        controls = {
            val status = when {
                ui.saving || end != null -> ""
                ui.hintLoading -> stringResource(R.string.hint_loading)
                view.over -> ""
                !ui.myTurn -> stringResource(R.string.status_thinking, labels.player(view.turn, teams))
                view.trickActive -> if (view.k == 1) stringResource(R.string.status_answer_one) else stringResource(R.string.status_answer, view.k)
                else -> stringResource(R.string.status_lead)
            }
            Controls(
                Moves(myTurn, view.trickActive && ui.myTurn, ui.canLead, ui.canBeat, ui.canDown, ui.canSwap, ui.canBura), status, ui.thinking || ui.hintLoading,
                { move(vm::lead) }, { move(vm::beat) }, { move(vm::throwDown) }, { move(vm::swap) }, { move(vm::bura) },
            )
        },
        over = {
            val fb = ui.feedback
            Notice(fb != null && end == null, Modifier.align(Alignment.TopCenter)) { fb?.let { FeedbackNote(it, labels, vm::dismissFeedback) } }
            val h = ui.hint
            Notice(h != null && ui.myTurn, Modifier.align(Alignment.TopCenter)) { h?.let { HintNote(it, labels, vm::dismissHint) } }
            LaunchedEffect(fb) {
                if (fb != null) {
                    delay(if (fb.loss <= 0.3) 1800 else 4500)
                    vm.dismissFeedback()
                }
            }
            val t = ui.tracker
            BottomSheet(counting && t != null, { counting = false }) {
                if (t != null) CountingView(t, view, labels, ui.showScore, ui.showTracker)
                BigButton(stringResource(R.string.close), { counting = false }, Modifier.fillMaxWidth(), Tone.SOFT)
            }
            val q = ui.question
            BottomSheet(q != null && table.idle, null, scrim = 0.2f) {
                if (q != null) {
                    QuestionText(q, labels, teams, ui.answer)
                    AnswerPad(q, labels, teams, ui.answer, vm::answerQuestion, vm::closeQuestion)
                }
            }
            BottomSheet(showEnd, null, paper = true, scrim = 0.25f) { if (end != null) RoundEnd(end, labels, teams, vm::nextRound, vm::restartSession, onBack) }
            BottomSheet(leaving, { leaving = false }) {
                Head(stringResource(R.string.leave_title))
                Text(stringResource(R.string.leave_text), color = look.inkSoft)
                BigButton(stringResource(R.string.leave_stay), { leaving = false }, Modifier.fillMaxWidth())
                BigButton(stringResource(R.string.leave_go), onBack, Modifier.fillMaxWidth(), Tone.SOFT)
            }
        },
    ) { m ->
        val seats = List(view.n) { Seat(labels.player(it, teams), turn = view.turn == it && !view.over) }
        TableScene(
            TableFeed(vm.key, view, ui.events), table, labels, seats, m, ui.selected, ui.highlight,
            onCard = if (myTurn) ({ c -> app.sounds.play(Snd.PICK); vm.toggle(c) }) else null,
        )
    }
    LaunchedEffect(showEnd) {
        if (showEnd) app.sounds.play(if (end.kozel == 0) Snd.GOAT else if (end.penalties[0] == 0) Snd.WIN else Snd.PLACE)
    }
}

/** Short note that comes down over the opponent's cards. */
@Composable
private fun Notice(open: Boolean, modifier: Modifier, content: @Composable () -> Unit) = AnimatedVisibility(
    open, modifier, enter = slideInVertically(spring(0.75f, 420f)) { -it } + fadeIn(), exit = slideOutVertically(tween(180)) { -it } + fadeOut(tween(180)),
) { Box(Modifier.windowInsetsPadding(WindowInsets.statusBars).padding(horizontal = 10.dp).padding(top = 62.dp)) { content() } }

@Composable
private fun NoteBox(back: androidx.compose.ui.graphics.Color, onClose: () -> Unit, content: @Composable ColumnScope.() -> Unit) =
    Column(Modifier.fillMaxWidth().clip(Corners.medium).background(back).clickable(onClick = onClose).padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp), content = content)

@Composable
private fun FeedbackNote(f: FeedbackUi, labels: Labels, onClose: () -> Unit) {
    val l = look
    val level = if (f.loss <= 0.3) 0 else if (f.loss <= 1.5) 1 else 2
    NoteBox(if (level == 0) l.goodSoft else if (level == 1) l.saffronSoft else l.badSoft, onClose) {
        val c = if (level == 0) l.good else if (level == 1) l.ink else l.bad
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
            Pic(if (level == 2) R.drawable.ic_wrong else R.drawable.ic_check, 22.dp, c)
            Text(
                when (level) { 0 -> stringResource(R.string.fb_best); 1 -> stringResource(R.string.fb_ok, fmt1(f.loss)); else -> stringResource(R.string.fb_mistake, fmt1(f.loss)) },
                color = c, style = Words.strong,
            )
        }
        if (level > 0) Text(stringResource(R.string.fb_better, moveText(f.best, labels)), color = l.ink, style = Words.body)
    }
}

@Composable
private fun HintNote(h: HintUi, labels: Labels, onClose: () -> Unit) {
    val l = look
    NoteBox(l.card, onClose) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
            Pic(R.drawable.ic_bulb, 24.dp, l.anorText)
            Text(moveText(h.move, labels), Modifier.weight(1f), l.ink, style = Words.name)
        }
        if (h.beatPercent >= 0) Text(stringResource(R.string.hint_beat, h.beatPercent), color = l.ink, style = Words.small)
        if (h.move.type == uz.burkozel.engine.Move.UP || h.move.type == uz.burkozel.engine.Move.DOWN) Text(stringResource(R.string.hint_table, h.tablePoints), color = l.ink, style = Words.small)
        Text(stringResource(R.string.hint_gap, fmt1(h.gap), h.samples), color = l.inkSoft, style = Words.small)
    }
}

@Composable
private fun ColumnScope.RoundEnd(end: RoundEndUi, labels: Labels, teams: Boolean, onNext: () -> Unit, onRestart: () -> Unit, onBack: () -> Unit) {
    val l = look
    val other = if (end.sides.size == 2) labels.side(end.sides[1], teams) else ""
    val title = when {
        end.kozel == 0 -> stringResource(R.string.end_me_kozel)
        end.kozel > 0 -> stringResource(R.string.end_kozel, labels.side(end.kozel, teams))
        end.penalties.all { it == 0 } -> stringResource(R.string.end_even)
        end.penalties[0] == 0 -> stringResource(R.string.end_mine)
        end.sides.size == 2 && end.penalties[1] == 0 -> stringResource(R.string.end_his, other)
        else -> stringResource(R.string.end_round)
    }
    RoundPage(
        stringResource(R.string.round_n, end.roundNo), title,
        end.sides.mapIndexed { i, s -> Side(labels.side(s, teams), end.totals[i], end.points[i], end.penalties[i], end.seenPoints[i]) },
        if (end.buraPlayer >= 0) stringResource(R.string.end_bura, labels.player(end.buraPlayer, teams)) else "",
    )
    var details by remember(end) { mutableStateOf(false) }
    val v = end.verdict
    if (v != null) Slip {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Pic(if (v.passed) R.drawable.ic_check else R.drawable.ic_wrong, 24.dp, if (v.passed) l.good else l.bad)
            Text(stringResource(if (v.passed) R.string.step_passed else R.string.step_failed), Modifier.weight(1f), if (v.passed) l.good else l.bad, style = Words.strong)
            if (v.passed) Stars(v.stars, 24.dp)
        }
        for (reason in v.reasons) Text(
            stringResource(
                when (reason) {
                    FailReason.QUIZ_ACCURACY -> R.string.fail_quiz
                    FailReason.TOO_FEW_QUESTIONS -> R.string.fail_few
                    FailReason.DECISION_LOSS -> R.string.fail_loss
                    FailReason.PENALTY -> R.string.fail_penalty
                }
            ),
            Modifier.padding(top = 6.dp), l.ink, style = Words.small,
        )
    }
    if (details) Slip {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(stringResource(R.string.session_decisions, end.decisions, end.mistakes, fmt1(end.avgLoss)), color = l.ink, style = Words.small)
            if (end.quizTotal > 0) Text(stringResource(R.string.session_quiz, end.quizCorrect, end.quizTotal), color = l.ink, style = Words.small)
            if (end.mistakeList.isNotEmpty()) {
                Divider()
                Text(stringResource(R.string.mistakes_title), color = l.ink, style = Words.strong)
                for (m in end.mistakeList) Text(stringResource(R.string.mistake_line, moveText(m.mine, labels), moveText(m.best, labels), fmt1(m.loss)), color = l.ink, style = Words.small)
            }
        }
    } else if (end.decisions > 0) BigButton(stringResource(R.string.end_details), { details = true }, Modifier.fillMaxWidth(), Tone.SOFT, icon = R.drawable.ic_learn, height = 50.dp)
    if (!end.sessionDone) BigButton(stringResource(R.string.next_round), onNext, Modifier.fillMaxWidth()) else {
        BigButton(stringResource(R.string.play_again), onRestart, Modifier.fillMaxWidth())
        BigButton(stringResource(R.string.end_home), onBack, Modifier.fillMaxWidth(), Tone.SOFT)
    }
}

