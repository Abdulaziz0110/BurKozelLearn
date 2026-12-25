package uz.burkozel.pro.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import uz.burkozel.engine.AnswerKind
import uz.burkozel.engine.Cards
import uz.burkozel.engine.Choice
import uz.burkozel.engine.Move
import uz.burkozel.engine.QType
import uz.burkozel.engine.Question
import uz.burkozel.pro.R

sealed class Answer {
    data class Number(val value: Int) : Answer()
    data class Pick(val index: Int) : Answer()
    data class Selection(val cards: Long) : Answer()
}

data class AnswerResult(val correct: Boolean, val answer: Answer)

fun grade(q: Question, a: Answer): Boolean = when (a) {
    is Answer.Number -> q.gradeNumber(a.value)
    is Answer.Pick -> q.gradeChoice(a.index)
    is Answer.Selection -> q.gradeCards(a.cards)
}

@Composable
fun moveText(m: Move, labels: Labels): String = when (m.type) {
    Move.LEAD -> stringResource(R.string.move_lead, labels.cards(m.mask))
    Move.UP -> stringResource(R.string.move_up, labels.cards(m.mask))
    Move.DOWN -> stringResource(R.string.move_down, labels.cards(m.mask))
    Move.SWAP -> stringResource(R.string.move_swap)
    else -> stringResource(R.string.move_bura)
}

@Composable
fun choiceText(c: Choice, labels: Labels, teams: Boolean): String = when (c) {
    is Choice.Range -> stringResource(R.string.range_percent, c.lo, c.hi)
    is Choice.YesNo -> stringResource(if (c.yes) R.string.yes else R.string.no)
    is Choice.MoveChoice -> moveText(c.move, labels)
    is Choice.PlayerChoice -> labels.player(c.player, teams)
}

@Composable
fun questionPrompt(q: Question, labels: Labels, teams: Boolean): String = when (q.type) {
    QType.POINTS_OF_SET -> stringResource(R.string.q_points_of_set)
    QType.BEATS -> stringResource(R.string.q_beats, labels.suitName(q.trump))
    QType.MY_POINTS -> stringResource(R.string.q_my_points)
    QType.OPP_POINTS -> stringResource(R.string.q_opp_points, labels.player(q.player, teams))
    QType.UNSEEN_HIGH -> stringResource(R.string.q_unseen_high)
    QType.TRUMPS_UNSEEN -> stringResource(R.string.q_trumps_unseen, labels.suitName(q.trump))
    QType.HIDDEN_POINTS -> stringResource(R.string.q_hidden_points)
    QType.MAX_BURIED -> stringResource(R.string.q_max_buried, q.facts[0])
    QType.NEED_POINTS -> stringResource(R.string.q_need_points)
    QType.TRUMP_STAY -> stringResource(R.string.q_trump_stay, labels.suitName(q.trump))
    QType.OPP_TRUMP_PROB -> stringResource(R.string.q_opp_trump_prob, labels.player(q.player, teams))
    QType.LEAD_BEAT_PROB -> stringResource(R.string.q_lead_beat_prob, labels.cards(q.subject), labels.player(q.player, teams))
    QType.BEST_MOVE -> stringResource(R.string.q_best_move)
    QType.HIDDEN_RECEIVER -> stringResource(R.string.q_hidden_receiver, labels.player(q.facts[0], teams))
}

@Composable
fun correctAnswerText(q: Question, labels: Labels, teams: Boolean): String = when (q.kind) {
    AnswerKind.NUMBER -> q.correctNumber.toString()
    AnswerKind.CARDS -> if (q.correctCards == 0L) stringResource(R.string.none_left) else labels.cards(q.correctCards)
    AnswerKind.CHOICE -> if (q.correctIndex in q.choices.indices) choiceText(q.choices[q.correctIndex], labels, teams) else ""
}

@Composable
fun explanation(q: Question, labels: Labels): String {
    val f = q.facts
    return when (q.type) {
        QType.POINTS_OF_SET -> stringResource(R.string.expl_points_of_set, q.correctNumber)
        QType.BEATS -> stringResource(if (q.correctIndex == 0) R.string.expl_beats_yes else R.string.expl_beats_no)
        QType.MY_POINTS, QType.OPP_POINTS ->
            if (f[0] > 0) stringResource(R.string.expl_points_buried, q.correctNumber, f[0])
            else stringResource(R.string.expl_points_plain, q.correctNumber)
        QType.UNSEEN_HIGH -> stringResource(R.string.expl_unseen_high, Cards.pointsOf(q.correctCards))
        QType.TRUMPS_UNSEEN -> {
            val others = 9 - f[0] - f[1] - f[2] - q.correctNumber
            stringResource(R.string.expl_trumps_unseen, f[0], f[1], f[2], others, q.correctNumber)
        }
        QType.HIDDEN_POINTS -> stringResource(R.string.expl_hidden_points, f[0], q.correctNumber)
        QType.MAX_BURIED -> stringResource(R.string.expl_max_buried, f[0], q.correctNumber)
        QType.NEED_POINTS -> stringResource(R.string.expl_need_points, f[0], f[1], q.correctNumber)
        QType.TRUMP_STAY -> stringResource(R.string.expl_trump_stay, f[0], f[1], f[2])
        QType.OPP_TRUMP_PROB, QType.LEAD_BEAT_PROB ->
            if (f[5] == 1) stringResource(R.string.expl_prob_known)
            else stringResource(R.string.expl_prob, f[0], f[1], f[2], fmt1(f[4] / 10.0), f[3])
        QType.BEST_MOVE -> stringResource(R.string.expl_best_move)
        QType.HIDDEN_RECEIVER -> stringResource(R.string.expl_hidden_receiver)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun QuestionPanel(
    q: Question,
    labels: Labels,
    teams: Boolean,
    result: AnswerResult?,
    onAnswer: (Answer) -> Unit,
    onNext: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var typed by remember(q) { mutableStateOf("") }
    var picked by remember(q) { mutableLongStateOf(0L) }
    Card(
        modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Column(Modifier.padding(12.dp)) {
            Text(stringResource(R.string.question_title), color = Gold, fontWeight = FontWeight.Bold, fontSize = 13.sp)
            Spacer(Modifier.height(4.dp))
            Text(questionPrompt(q, labels, teams), fontSize = 17.sp)
            Spacer(Modifier.height(8.dp))
            when (q.type) {
                QType.POINTS_OF_SET -> CardRow(q.subject, labels, 52)
                QType.BEATS -> {
                    Text(stringResource(R.string.beats_attack), fontSize = 13.sp)
                    CardRow(q.attack, labels, 48)
                    Spacer(Modifier.height(4.dp))
                    Text(stringResource(R.string.beats_defence), fontSize = 13.sp)
                    CardRow(q.subject, labels, 48)
                }
                else -> {}
            }
            Spacer(Modifier.height(8.dp))
            if (result == null) {
                when (q.kind) {
                    AnswerKind.NUMBER -> Keypad(typed, { typed = it }) {
                        val v = typed.toIntOrNull()
                        if (v != null) onAnswer(Answer.Number(v))
                    }
                    AnswerKind.CHOICE -> Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        q.choices.forEachIndexed { i, c ->
                            OutlinedButton(onClick = { onAnswer(Answer.Pick(i)) }, modifier = Modifier.fillMaxWidth()) {
                                Text(choiceText(c, labels, teams))
                            }
                        }
                    }
                    AnswerKind.CARDS -> {
                        Text(stringResource(R.string.select_cards_hint), fontSize = 13.sp)
                        Spacer(Modifier.height(4.dp))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            for (c in Cards.list(q.cardPool).sortedByDescending { it }) {
                                PlayingCard(
                                    c, labels, Modifier.width(40.dp), selected = Cards.has(picked, c),
                                    onClick = { picked = picked xor Cards.bit(c) },
                                )
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        Button(onClick = { onAnswer(Answer.Selection(picked)) }, modifier = Modifier.fillMaxWidth()) {
                            Text(stringResource(R.string.answer_ok))
                        }
                    }
                }
            } else {
                Text(
                    if (result.correct) stringResource(R.string.answer_correct)
                    else stringResource(R.string.answer_wrong, correctAnswerText(q, labels, teams)),
                    color = if (result.correct) GoodGreen else BadRed,
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp,
                )
                if (q.type == QType.UNSEEN_HIGH && result.correct) {
                    Text(correctAnswerText(q, labels, teams), fontSize = 14.sp)
                }
                Spacer(Modifier.height(4.dp))
                Text(explanation(q, labels), fontSize = 14.sp)
                if (q.type == QType.BEST_MOVE) {
                    Spacer(Modifier.height(4.dp))
                    q.choices.forEachIndexed { i, c ->
                        if (c is Choice.MoveChoice) {
                            val line = if (c.loss < 0.05) stringResource(R.string.move_line_best, moveText(c.move, labels))
                            else stringResource(R.string.move_line_loss, moveText(c.move, labels), fmt1(c.loss))
                            Text(line, fontSize = 13.sp, color = if (i == q.correctIndex) GoodGreen else MaterialTheme.colorScheme.onSurface)
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Button(onClick = onNext, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.next)) }
            }
        }
    }
}
