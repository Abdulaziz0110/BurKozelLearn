package uz.burkozel.pro.ui.drill

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import uz.burkozel.engine.Cards
import uz.burkozel.engine.TrickLog
import uz.burkozel.pro.R
import uz.burkozel.pro.ui.LocalApp
import uz.burkozel.pro.ui.look.CardPicture
import uz.burkozel.pro.ui.look.Corners
import uz.burkozel.pro.ui.look.Velvet
import uz.burkozel.pro.ui.look.Words
import uz.burkozel.pro.ui.look.cardCorner
import uz.burkozel.pro.ui.look.look
import uz.burkozel.pro.ui.parts.AnswerPad
import uz.burkozel.pro.ui.parts.BigButton
import uz.burkozel.pro.ui.parts.CountingView
import uz.burkozel.pro.ui.parts.Labels
import uz.burkozel.pro.ui.parts.Meter
import uz.burkozel.pro.ui.parts.Page
import uz.burkozel.pro.ui.parts.Pic
import uz.burkozel.pro.ui.parts.QuestionText
import uz.burkozel.pro.ui.parts.Slip
import uz.burkozel.pro.ui.parts.Stars
import uz.burkozel.pro.ui.parts.Tone
import uz.burkozel.pro.ui.parts.Waiting
import uz.burkozel.pro.ui.parts.rememberLabels
import uz.burkozel.pro.ui.table.Seat
import uz.burkozel.pro.ui.table.Snd
import uz.burkozel.pro.ui.table.TableFeed
import uz.burkozel.pro.ui.table.TableScene
import uz.burkozel.pro.ui.table.rememberTable
import uz.burkozel.pro.ui.table.velvet

@Composable
fun DrillScreen(vm: DrillViewModel, title: String, onBack: () -> Unit) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    val app = LocalApp.current
    val l = look
    val labels = rememberLabels(ui.board?.n ?: ui.flash?.n ?: 2)
    LaunchedEffect(ui.result) { ui.result?.let { app.sounds.play(if (it.correct) Snd.WIN else Snd.PLACE) } }
    Page(title, onBack, action = {
        if (ui.phase != DrillPhase.DONE && ui.total > 0) Row(Modifier.padding(end = 14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Pic(R.drawable.ic_check, 20.dp, l.good)
            Text(ui.correct.toString(), color = l.good, style = Words.head)
        }
    }) {
        if (ui.phase != DrillPhase.DONE && ui.total > 0) Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Meter(ui.index.toFloat() / ui.total, Modifier.weight(1f))
            Text(stringResource(R.string.of_count, minOf(ui.index + 1, ui.total), ui.total), color = l.inkSoft, style = Words.small)
        }
        when (ui.phase) {
            DrillPhase.LOADING -> Column(Modifier.weight(1f).fillMaxWidth(), Arrangement.spacedBy(16.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
                Waiting(l.anorText, size = 12.dp)
                Text(stringResource(R.string.preparing), color = l.inkSoft)
            }
            DrillPhase.FLASH -> ui.flash?.let { Flash(it, labels, vm::skipFlash) }
            DrillPhase.QUESTION -> Asking(ui, labels, vm)
            DrillPhase.DONE -> Done(ui, vm::restart, onBack)
        }
    }
}

@Composable
private fun ColumnScope.Asking(ui: DrillUi, labels: Labels, vm: DrillViewModel) {
    val q = ui.question ?: return
    val b = ui.board
    val teams = b?.teams ?: false
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        QuestionText(q, labels, teams, ui.result)
        if (b != null) {
            val table = rememberTable()
            TableScene(TableFeed(ui.index, b, emptyList()), table, labels, List(b.n) { Seat(labels.player(it, teams)) }, Modifier.fillMaxWidth().height(380.dp).clip(Corners.medium))
        }
        val t = ui.tracker
        if (t != null && b != null) Slip { CountingView(t, b, labels, score = false, cards = true) }
    }
    AnswerPad(q, labels, teams, ui.result, vm::answer, vm::proceed, Modifier.padding(horizontal = 16.dp).padding(top = 8.dp, bottom = 12.dp))
}

/** Tricks of the past are shown one after another and have to be remembered. */
@Composable
private fun ColumnScope.Flash(f: FlashUi, labels: Labels, onNext: () -> Unit) {
    val l = look
    Text(stringResource(R.string.flash_title, f.pos + 1, f.count), Modifier.padding(horizontal = 16.dp).padding(bottom = 10.dp), l.ink, style = Words.head)
    Box(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 12.dp).clip(Corners.medium).velvet()) {
        AnimatedContent(
            f, Modifier.fillMaxSize(), contentKey = { it.pos },
            transitionSpec = { (slideInHorizontally(spring(0.85f, 300f)) { it } + fadeIn(tween(150))) togetherWith (slideOutVertically(tween(220)) { h -> if (targetState.pos > 0 && initialState.item.winner == 0) h else -h } + fadeOut(tween(220))) },
            label = "trick",
        ) { Trick(it, labels) }
    }
    BigButton(stringResource(R.string.flash_next), onNext, Modifier.fillMaxWidth().padding(16.dp), Tone.SOFT)
}

@Composable
private fun Trick(f: FlashUi, labels: Labels) {
    val item = f.item
    Column(Modifier.fillMaxSize().padding(16.dp), Arrangement.spacedBy(14.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
        when (item.kind) {
            TrickLog.SWAP -> Text(stringResource(R.string.log_swap, labels.player(item.leader, f.teams)), color = Velvet.text, style = Words.name, textAlign = TextAlign.Center)
            TrickLog.BURA -> Text(stringResource(R.string.log_bura, labels.player(item.leader, f.teams)), color = Velvet.text, style = Words.name, textAlign = TextAlign.Center)
            else -> {
                val gold = look.saffron
                for (i in 0 until f.n) {
                    val p = (item.leader + i) % f.n
                    val m = item.played[p]
                    if (m == 0L) continue
                    val won = p == item.winner
                    val faces = if (item.up[p] || p == 0) Cards.list(m).sortedByDescending { it } else List(Cards.count(m)) { -1 }
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text(
                            labels.player(p, f.teams) + if (!item.up[p]) " · " + stringResource(R.string.face_down) else "",
                            color = if (won) gold else Velvet.text, style = Words.strong,
                        )
                        val w = if (f.n == 2) 66.dp else 52.dp
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            for (c in faces) CardPicture(c, w, Modifier.border(if (won) 2.5.dp else 0.dp, if (won) gold else Color.Transparent, RoundedCornerShape(cardCorner(w))), faded = !item.up[p] && p == 0, label = if (c >= 0) labels.speak(c) else "")
                        }
                    }
                }
                Text(stringResource(R.string.trick_taken_by, labels.player(item.winner, f.teams)), color = gold, style = Words.head)
                if (item.hiddenCard >= 0) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    CardPicture(item.hiddenCard, 46.dp)
                    Text(stringResource(R.string.log_hidden, labels.player(item.hiddenTo, f.teams), labels.suitName(item.trumpAfter)), color = Velvet.text, style = Words.strong)
                }
            }
        }
    }
}

@Composable
private fun ColumnScope.Done(ui: DrillUi, onRetry: () -> Unit, onBack: () -> Unit) {
    val l = look
    Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp), Arrangement.spacedBy(12.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
        Text(stringResource(R.string.of_count, ui.correct, ui.total), color = l.pen, style = Words.pen.copy(fontSize = Words.hero.fontSize * 2, lineHeight = Words.hero.lineHeight * 2))
        if (ui.scored) {
            if (ui.passed) Stars(ui.stars, 44.dp)
            Text(
                if (ui.passed) stringResource(R.string.step_passed) else stringResource(R.string.drill_failed, ui.need),
                color = if (ui.passed) l.good else l.bad, style = Words.name, textAlign = TextAlign.Center,
            )
        }
        Spacer(Modifier.size(8.dp))
    }
    Column(Modifier.background(Color.Transparent).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        BigButton(stringResource(if (ui.passed && ui.scored) R.string.go_on else R.string.retry), if (ui.passed && ui.scored) onBack else onRetry, Modifier.fillMaxWidth())
        BigButton(stringResource(if (ui.passed && ui.scored) R.string.retry else R.string.back), if (ui.passed && ui.scored) onRetry else onBack, Modifier.fillMaxWidth(), Tone.SOFT)
    }
}
