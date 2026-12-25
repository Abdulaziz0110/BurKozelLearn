package uz.burkozel.pro.ui.parts

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import uz.burkozel.engine.AnswerKind
import uz.burkozel.engine.Cards
import uz.burkozel.engine.Choice
import uz.burkozel.engine.Move
import uz.burkozel.engine.QType
import uz.burkozel.engine.Question
import uz.burkozel.pro.R
import uz.burkozel.pro.ui.look.CardPicture
import uz.burkozel.pro.ui.look.Corners
import uz.burkozel.pro.ui.look.Words
import uz.burkozel.pro.ui.look.cardCorner
import uz.burkozel.pro.ui.look.look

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
fun explanation(q: Question): String {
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

/** Cards side by side; they become narrower when there are many. */
@Composable
fun CardLine(cards: Long, labels: Labels, width: Dp, modifier: Modifier = Modifier, faded: Boolean = false) {
    val list = Cards.list(cards).sortedByDescending { it }
    androidx.compose.foundation.layout.BoxWithConstraints(modifier) {
        val gap = 5.dp
        val w = minOf(width, (maxWidth - gap * (list.size - 1).coerceAtLeast(0)) / list.size.coerceAtLeast(1))
        Row(horizontalArrangement = Arrangement.spacedBy(gap)) { for (c in list) CardPicture(c, w, faded = faded, label = labels.speak(c)) }
    }
}

/** The question itself, and after the answer what is right and why. */
@Composable
fun QuestionText(q: Question, labels: Labels, teams: Boolean, result: AnswerResult?, modifier: Modifier = Modifier) {
    val l = look
    Column(modifier.fillMaxWidth().animateContentSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(questionPrompt(q, labels, teams), color = l.ink, style = Words.name)
        when (q.type) {
            QType.POINTS_OF_SET -> CardLine(q.subject, labels, 84.dp)
            QType.BEATS -> Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(stringResource(R.string.beats_attack), color = l.inkSoft, style = Words.small)
                    CardLine(q.attack, labels, 76.dp)
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(stringResource(R.string.beats_defence), color = l.inkSoft, style = Words.small)
                    CardLine(q.subject, labels, 76.dp)
                }
            }
            else -> Unit
        }
        if (result != null) {
            val good = result.correct
            Column(Modifier.fillMaxWidth().clip(Corners.medium).background(if (good) l.goodSoft else l.badSoft).padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                    Pic(if (good) R.drawable.ic_check else R.drawable.ic_wrong, 22.dp, if (good) l.good else l.bad)
                    Text(
                        if (good) stringResource(R.string.answer_correct) else stringResource(R.string.answer_wrong, correctAnswerText(q, labels, teams)),
                        color = if (good) l.good else l.bad, style = Words.strong,
                    )
                }
                if (q.type == QType.UNSEEN_HIGH && good) Text(correctAnswerText(q, labels, teams), color = l.ink, style = Words.body)
                Text(explanation(q), color = l.ink, style = Words.small)
                if (q.type == QType.BEST_MOVE) q.choices.forEachIndexed { i, c ->
                    if (c is Choice.MoveChoice) Text(
                        if (c.loss < 0.05) stringResource(R.string.move_line_best, moveText(c.move, labels)) else stringResource(R.string.move_line_loss, moveText(c.move, labels), fmt1(c.loss)),
                        color = if (i == q.correctIndex) l.good else l.ink, style = Words.small,
                    )
                }
            }
        }
    }
}

/** Where the answer is given: digits, choices or cards; after the answer a button to go on. */
@Composable
fun AnswerPad(q: Question, labels: Labels, teams: Boolean, result: AnswerResult?, onAnswer: (Answer) -> Unit, onNext: () -> Unit, modifier: Modifier = Modifier) {
    var typed by remember(q) { mutableStateOf("") }
    var picked by remember(q) { mutableLongStateOf(0L) }
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (result != null) {
            BigButton(stringResource(R.string.next), onNext, Modifier.fillMaxWidth())
            return@Column
        }
        when (q.kind) {
            AnswerKind.NUMBER -> Keypad(typed, 3, { typed = it }, stringResource(R.string.answer_ok)) { typed.toIntOrNull()?.let { onAnswer(Answer.Number(it)) } }
            AnswerKind.CHOICE -> {
                val short = q.choices.none { it is Choice.MoveChoice }
                if (short) q.choices.chunked(2).forEachIndexed { row, two ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        two.forEachIndexed { k, c -> BigButton(choiceText(c, labels, teams), { onAnswer(Answer.Pick(row * 2 + k)) }, Modifier.weight(1f), Tone.SOFT) }
                    }
                } else q.choices.forEachIndexed { i, c -> BigButton(choiceText(c, labels, teams), { onAnswer(Answer.Pick(i)) }, Modifier.fillMaxWidth(), Tone.SOFT, height = 52.dp) }
            }
            AnswerKind.CARDS -> {
                val pool = Cards.list(q.cardPool).sortedByDescending { it }
                CardChoice(pool, labels, picked) { picked = picked xor Cards.bit(it) }
                BigButton(stringResource(if (picked == 0L) R.string.answer_none else R.string.answer_ok), { onAnswer(Answer.Selection(picked)) }, Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
private fun CardChoice(pool: List<Int>, labels: Labels, picked: Long, onPick: (Int) -> Unit) {
    val l = look
    val width = 58.dp
    Column(Modifier.fillMaxWidth().padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        for (row in pool.chunked(4)) Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            for (c in row) {
                val on = Cards.has(picked, c)
                val up by animateDpAsState(if (on) (-8).dp else 0.dp, label = "card")
                val name = labels.speak(c)
                Box(
                    Modifier.offset { IntOffset(0, up.roundToPx()) }.clip(RoundedCornerShape(cardCorner(width))).clickable(role = Role.Checkbox) { onPick(c) }
                        .semantics { contentDescription = name; selected = on }.border(if (on) 3.dp else 0.dp, if (on) l.saffron else Color.Transparent, RoundedCornerShape(cardCorner(width)))
                ) { CardPicture(c, width) }
            }
        }
    }
}

/** Large digits under the thumb. */
@Composable
fun Keypad(value: String, max: Int, onValue: (String) -> Unit, done: String, showValue: Boolean = true, onDone: () -> Unit) {
    val l = look
    if (showValue) Box(Modifier.fillMaxWidth().heightIn(min = 48.dp), contentAlignment = Alignment.Center) {
        if (value.isEmpty()) Text(stringResource(R.string.answer_placeholder), color = l.inkSoft, style = Words.body) else Text(value, color = l.pen, style = Words.hero)
    }
    @Composable
    fun Key(text: String, modifier: Modifier, onClick: () -> Unit) = Box(
        modifier.heightIn(min = 52.dp).clip(Corners.small).background(l.soft).clickable(role = Role.Button, onClick = onClick), contentAlignment = Alignment.Center,
    ) { Text(text, color = l.ink, style = Words.title) }
    for (row in listOf("123", "456", "789")) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
        for (d in row) Key(d.toString(), Modifier.weight(1f)) { if (value.length < max) onValue(value + d) }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
        val erase = stringResource(R.string.erase)
        Box(
            Modifier.weight(1f).heightIn(min = 52.dp).clip(Corners.small).background(l.soft).clickable(role = Role.Button) { onValue(value.dropLast(1)) }.semantics { contentDescription = erase },
            contentAlignment = Alignment.Center,
        ) { Pic(R.drawable.ic_backspace, 24.dp, l.ink) }
        Key("0", Modifier.weight(1f)) { if (value.length < max) onValue(value + "0") }
        BigButton(done, onDone, Modifier.weight(1f), enabled = value.isNotEmpty() && (showValue || value.length == max), height = 52.dp)
    }
    Spacer(Modifier.size(0.dp))
}
