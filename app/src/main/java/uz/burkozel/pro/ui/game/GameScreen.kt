package uz.burkozel.pro.ui.game

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import uz.burkozel.engine.Cards
import uz.burkozel.engine.FailReason
import uz.burkozel.engine.Move
import uz.burkozel.pro.R
import uz.burkozel.pro.ui.BackTopBar
import uz.burkozel.pro.ui.BadRed
import uz.burkozel.pro.ui.BoardView
import uz.burkozel.pro.ui.Gold
import uz.burkozel.pro.ui.GoodGreen
import uz.burkozel.pro.ui.Labels
import uz.burkozel.pro.ui.QuestionPanel
import uz.burkozel.pro.ui.ScoreView
import uz.burkozel.pro.ui.SoftGold
import uz.burkozel.pro.ui.TrackerView
import uz.burkozel.pro.ui.fmt1
import uz.burkozel.pro.ui.moveText
import uz.burkozel.pro.ui.rememberLabels

@Composable
fun GameScreen(vm: GameViewModel, title: String, onBack: () -> Unit) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    val labels = rememberLabels()
    val teams = vm.teams
    Scaffold(topBar = { BackTopBar(title, onBack) }) { padding ->
        Column(
            Modifier
                .padding(padding)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            val totalsLine = ui.sides.indices.joinToString("  ·  ") { i ->
                labels.player(ui.sides[i], teams) + " " + ui.totals[i]
            }
            Text(
                if (ui.rounds > 0) stringResource(R.string.round_of, ui.roundNo, ui.rounds, totalsLine)
                else stringResource(R.string.round_free, ui.roundNo, totalsLine),
                fontSize = 13.sp,
            )
            val b = ui.board
            if (b != null) {
                BoardView(b, labels, ui.selected, ui.highlight, onCard = if (ui.myTurn && ui.question == null) ({ c: Int -> vm.toggle(c) }) else null)
            }
            StatusLine(ui, labels, teams)

            val q = ui.question
            val end = ui.roundEnd
            if (q != null) {
                QuestionPanel(q, labels, teams, ui.answer, onAnswer = { vm.answerQuestion(it) }, onNext = { vm.closeQuestion() })
            } else if (end != null) {
                RoundEndView(end, labels, teams, onNext = { vm.nextRound() }, onRestart = { vm.restartSession() }, onBack = onBack)
            } else if (ui.myTurn) {
                Actions(ui, vm)
            }

            val fb = ui.feedback
            if (fb != null) FeedbackView(fb, labels) { vm.dismissFeedback() }
            val h = ui.hint
            if (h != null) HintView(h, labels)
            val t = ui.tracker
            if (t != null && b != null) {
                if (ui.showScore) ScoreView(t, b, labels)
                if (ui.showTracker) TrackerView(t, b, labels)
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun StatusLine(ui: GameUi, labels: Labels, teams: Boolean) {
    val b = ui.board ?: return
    val text = when {
        ui.saving -> stringResource(R.string.status_counting)
        ui.roundEnd != null -> stringResource(R.string.status_round_over)
        ui.thinking -> stringResource(R.string.status_thinking, labels.player(b.turn, teams))
        ui.myTurn && b.trickActive -> stringResource(R.string.status_respond, ui.k)
        ui.myTurn -> stringResource(R.string.status_lead, ui.maxLead)
        else -> ""
    }
    val ev = ui.lastEvent
    if (ev != null) {
        val who = labels.player(ev.player, teams)
        val line = when (ev.move.type) {
            Move.LEAD -> stringResource(R.string.ev_lead, who, labels.cards(ev.move.mask))
            Move.UP -> stringResource(R.string.ev_up, who, labels.cards(ev.move.mask))
            Move.DOWN ->
                if (ev.player == 0) stringResource(R.string.ev_down_own, who, labels.cards(ev.move.mask))
                else stringResource(R.string.ev_down, who, Cards.count(ev.move.mask))
            Move.SWAP -> stringResource(R.string.ev_swap, who)
            else -> stringResource(R.string.ev_bura, who)
        }
        Text(line, fontSize = 13.sp)
    }
    if (text.isNotEmpty()) Text(text, color = Gold, fontSize = 14.sp, fontWeight = FontWeight.Bold)
}

@Composable
private fun Actions(ui: GameUi, vm: GameViewModel) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        val b = ui.board
        if (b != null && b.trickActive) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Button(onClick = { vm.beat() }, enabled = ui.canBeat, modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.action_beat))
                }
                OutlinedButton(onClick = { vm.throwDown() }, enabled = ui.canDown, modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.action_down))
                }
            }
        } else {
            Button(onClick = { vm.lead() }, enabled = ui.canLead, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.action_lead))
            }
        }
        if (ui.canSwap || ui.canBura) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (ui.canSwap) {
                    OutlinedButton(onClick = { vm.swap() }, modifier = Modifier.weight(1f)) { Text(stringResource(R.string.action_swap)) }
                }
                if (ui.canBura) {
                    Button(onClick = { vm.bura() }, modifier = Modifier.weight(1f)) { Text(stringResource(R.string.action_bura)) }
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (ui.hintsAllowed) {
                OutlinedButton(onClick = { vm.requestHint() }, enabled = !ui.hintLoading, modifier = Modifier.weight(1f)) {
                    Text(stringResource(if (ui.hintLoading) R.string.hint_loading else R.string.action_hint))
                }
            }
            TextButton(onClick = { vm.clearSelection() }, enabled = ui.selected != 0L, modifier = Modifier.weight(1f)) {
                Text(stringResource(R.string.action_clear))
            }
        }
    }
}

@Composable
private fun Panel(content: @Composable () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.surface)
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) { content() }
}

@Composable
private fun FeedbackView(f: FeedbackUi, labels: Labels, onClose: () -> Unit) {
    Panel {
        if (f.loss <= 0.3) {
            Text(stringResource(R.string.fb_best), color = GoodGreen, fontWeight = FontWeight.Bold)
        } else if (f.loss <= 1.5) {
            Text(stringResource(R.string.fb_ok, fmt1(f.loss)), color = SoftGold, fontWeight = FontWeight.Bold)
            Text(stringResource(R.string.fb_better, moveText(f.best, labels)), fontSize = 13.sp)
        } else {
            Text(stringResource(R.string.fb_mistake, fmt1(f.loss)), color = BadRed, fontWeight = FontWeight.Bold)
            Text(stringResource(R.string.fb_better, moveText(f.best, labels)), fontSize = 13.sp)
        }
        TextButton(onClick = onClose) { Text(stringResource(R.string.close)) }
    }
}

@Composable
private fun HintView(h: HintUi, labels: Labels) {
    Panel {
        Text(stringResource(R.string.hint_title), color = Gold, fontWeight = FontWeight.Bold)
        Text(stringResource(R.string.hint_move, moveText(h.move, labels)), fontSize = 15.sp)
        Text(stringResource(R.string.hint_ev, fmt1(h.ev), fmt1(h.gap), h.samples), fontSize = 13.sp)
        if (h.beatPercent >= 0) Text(stringResource(R.string.hint_beat, h.beatPercent), fontSize = 13.sp)
        if (h.move.type == Move.UP || h.move.type == Move.DOWN) Text(stringResource(R.string.hint_table, h.tablePoints), fontSize = 13.sp)
        Text(stringResource(R.string.hint_units), fontSize = 12.sp)
    }
}

@Composable
private fun RoundEndView(end: RoundEndUi, labels: Labels, teams: Boolean, onNext: () -> Unit, onRestart: () -> Unit, onBack: () -> Unit) {
    Panel {
        Text(stringResource(R.string.round_result, end.roundNo), color = Gold, fontWeight = FontWeight.Bold, fontSize = 17.sp)
        if (end.buraPlayer >= 0) Text(stringResource(R.string.bura_by, labels.player(end.buraPlayer, teams)), color = Gold)
        for (i in end.sides.indices) {
            Text(
                stringResource(
                    R.string.result_line,
                    labels.player(end.sides[i], teams), end.points[i], end.seenPoints[i], end.penalties[i], end.totals[i],
                ),
                fontSize = 14.sp,
            )
        }
        Spacer(Modifier.height(4.dp))
        Text(stringResource(R.string.session_decisions, end.decisions, end.mistakes, fmt1(end.avgLoss)), fontSize = 13.sp)
        if (end.quizTotal > 0) Text(stringResource(R.string.session_quiz, end.quizCorrect, end.quizTotal), fontSize = 13.sp)
        if (end.mistakeList.isNotEmpty()) {
            Text(stringResource(R.string.mistakes_title), fontWeight = FontWeight.Bold, fontSize = 13.sp)
            for (m in end.mistakeList) {
                Text(stringResource(R.string.mistake_line, moveText(m.mine, labels), moveText(m.best, labels), fmt1(m.loss)), fontSize = 12.sp)
            }
        }
        if (end.kozel >= 0) {
            Text(stringResource(R.string.kozel_is, labels.player(end.kozel, teams)), color = Gold, fontWeight = FontWeight.Bold)
        }
        val v = end.verdict
        if (v != null) {
            Spacer(Modifier.height(4.dp))
            Text(
                stringResource(if (v.passed) R.string.step_passed else R.string.step_failed),
                color = if (v.passed) GoodGreen else BadRed,
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp,
            )
            if (v.passed) {
                Row {
                    repeat(3) { i ->
                        Icon(Icons.Filled.Star, contentDescription = null, tint = if (i < v.stars) Gold else MaterialTheme.colorScheme.surfaceVariant)
                    }
                }
            }
            for (reason in v.reasons) {
                val res = when (reason) {
                    FailReason.QUIZ_ACCURACY -> R.string.fail_quiz
                    FailReason.TOO_FEW_QUESTIONS -> R.string.fail_few
                    FailReason.DECISION_LOSS -> R.string.fail_loss
                    FailReason.PENALTY -> R.string.fail_penalty
                }
                Text(stringResource(res), fontSize = 13.sp, color = BadRed)
            }
        }
        Spacer(Modifier.height(6.dp))
        if (!end.sessionDone) {
            Button(onClick = onNext, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.next_round)) }
        } else {
            Button(onClick = onRestart, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.play_again)) }
            OutlinedButton(onClick = onBack, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.back)) }
        }
    }
}
