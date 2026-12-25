package uz.burkozel.pro.ui.drill

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import uz.burkozel.engine.Cards
import uz.burkozel.engine.TrickLog
import uz.burkozel.pro.R
import uz.burkozel.pro.ui.BackTopBar
import uz.burkozel.pro.ui.BadRed
import uz.burkozel.pro.ui.BoardView
import uz.burkozel.pro.ui.CardBack
import uz.burkozel.pro.ui.CardRow
import uz.burkozel.pro.ui.Gold
import uz.burkozel.pro.ui.GoodGreen
import uz.burkozel.pro.ui.Labels
import uz.burkozel.pro.ui.QuestionPanel
import uz.burkozel.pro.ui.TableGreen
import uz.burkozel.pro.ui.TrackerView
import uz.burkozel.pro.ui.rememberLabels

@Composable
fun DrillScreen(vm: DrillViewModel, title: String, onBack: () -> Unit) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    val labels = rememberLabels()
    Scaffold(topBar = { BackTopBar(title, onBack) }) { padding ->
        Column(
            Modifier
                .padding(padding)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (ui.phase != DrillPhase.DONE && ui.total > 0) {
                Text(stringResource(R.string.drill_progress, minOf(ui.index + 1, ui.total), ui.total, ui.correct), fontSize = 13.sp)
                LinearProgressIndicator(
                    progress = { ui.index.toFloat() / ui.total },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            when (ui.phase) {
                DrillPhase.LOADING -> Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Spacer(Modifier.height(40.dp))
                    CircularProgressIndicator()
                    Spacer(Modifier.height(12.dp))
                    Text(stringResource(R.string.preparing))
                }
                DrillPhase.FLASH -> {
                    val f = ui.flash
                    if (f != null) {
                        Text(stringResource(R.string.flash_title, f.pos + 1, f.count), fontWeight = FontWeight.Bold, color = Gold)
                        Text(stringResource(R.string.flash_hint), fontSize = 13.sp)
                        FlashView(f, labels)
                        Button(onClick = { vm.skipFlash() }, modifier = Modifier.fillMaxWidth()) {
                            Text(stringResource(R.string.flash_next))
                        }
                    }
                }
                DrillPhase.QUESTION -> {
                    val q = ui.question
                    val b = ui.board
                    if (b != null) BoardView(b, labels)
                    val t = ui.tracker
                    if (t != null && b != null) TrackerView(t, b, labels)
                    if (q != null) {
                        QuestionPanel(
                            q, labels, b?.teams ?: false, ui.result,
                            onAnswer = { vm.answer(it) },
                            onNext = { vm.proceed() },
                        )
                    }
                }
                DrillPhase.DONE -> DoneView(ui, onRetry = { vm.restart() }, onBack = onBack)
            }
        }
    }
}

@Composable
fun FlashView(f: FlashUi, labels: Labels) {
    val item = f.item
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(TableGreen)
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        when (item.kind) {
            TrickLog.SWAP -> Text(stringResource(R.string.log_swap, labels.player(item.leader, f.teams)))
            TrickLog.BURA -> Text(stringResource(R.string.log_bura, labels.player(item.leader, f.teams)))
            else -> {
                for (i in 0 until f.n) {
                    val p = (item.leader + i) % f.n
                    val m = item.played[p]
                    if (m == 0L) continue
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(labels.player(p, f.teams), modifier = Modifier.width(70.dp), fontSize = 13.sp)
                        if (item.up[p] || p == 0) {
                            CardRow(m, labels, 40, dim = !item.up[p])
                        } else {
                            Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                repeat(Cards.count(m)) { CardBack(Modifier.width(40.dp)) }
                            }
                        }
                        if (!item.up[p]) {
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.face_down), fontSize = 11.sp)
                        }
                    }
                }
                Text(stringResource(R.string.trick_taken_by, labels.player(item.winner, f.teams)), color = Gold)
                if (item.hiddenCard >= 0) {
                    Text(
                        stringResource(
                            R.string.log_hidden,
                            labels.player(item.hiddenTo, f.teams),
                            labels.card(item.hiddenCard),
                            labels.suitName(item.trumpAfter),
                        ),
                        color = Gold,
                    )
                }
            }
        }
    }
}

@Composable
private fun DoneView(ui: DrillUi, onRetry: () -> Unit, onBack: () -> Unit) {
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Spacer(Modifier.height(20.dp))
        Text(stringResource(R.string.drill_result, ui.correct, ui.total), fontSize = 22.sp, fontWeight = FontWeight.Bold)
        if (ui.scored) {
            Text(
                if (ui.passed) stringResource(R.string.step_passed) else stringResource(R.string.drill_failed, ui.need),
                color = if (ui.passed) GoodGreen else BadRed,
                fontSize = 16.sp,
            )
            Row {
                repeat(3) { i ->
                    Icon(
                        Icons.Filled.Star,
                        contentDescription = null,
                        tint = if (i < ui.stars) Gold else MaterialTheme.colorScheme.surfaceVariant,
                    )
                }
            }
        }
        Button(onClick = onRetry, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.retry)) }
        OutlinedButton(onClick = onBack, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.back)) }
    }
}
