package uz.burkozel.pro.ui.parts

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import uz.burkozel.engine.Cards
import uz.burkozel.engine.Coach
import uz.burkozel.engine.TableView
import uz.burkozel.pro.R
import uz.burkozel.pro.ui.look.CardRed
import uz.burkozel.pro.ui.look.Corners
import uz.burkozel.pro.ui.look.SuitSign
import uz.burkozel.pro.ui.look.Words
import uz.burkozel.pro.ui.look.look

/** Red and black suits on the page, readable in both themes. */
@Composable
fun suitInk(suit: Int): Color = if (suit < 2) look.ink else if (look.dark) Color(0xFFFF8FA0) else CardRed

/** All 36 cards: the ones that have not been seen yet stand out, the seen ones are crossed out. */
@Composable
fun UnseenCards(t: Coach.Tracker, trump: Int, labels: Labels, modifier: Modifier = Modifier) {
    val l = look
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        for (s in 0 until 4) {
            val say = labels.suitName(s) + ": " + Cards.list(t.unseenBySuit[s]).sortedByDescending { it }.joinToString(" ") { labels.rank(it) }
            Row(
                Modifier.fillMaxWidth().clip(Corners.small).background(if (s == trump) l.saffronSoft else Color.Transparent).padding(vertical = 2.dp).clearAndSetSemantics { contentDescription = say },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.width(34.dp), contentAlignment = Alignment.Center) { SuitSign(s, Modifier.size(20.dp), suitInk(s)) }
                for (r in Cards.ACE downTo 0) {
                    val c = Cards.card(s, r)
                    val hidden = Cards.has(t.unseenBySuit[s], c)
                    Box(
                        Modifier.weight(1f).height(34.dp).padding(horizontal = 1.5.dp).background(if (hidden) l.card else Color.Transparent, RoundedCornerShape(6.dp)).drawWithContent {
                            drawContent()
                            if (!hidden) drawLine(l.inkSoft.copy(alpha = 0.6f), Offset(size.width * 0.2f, size.height * 0.64f), Offset(size.width * 0.8f, size.height * 0.36f), 1.6.dp.toPx(), StrokeCap.Round)
                        },
                        contentAlignment = Alignment.Center,
                    ) { Line(labels.rank(c), if (hidden) Words.strong else Words.small, if (hidden) suitInk(s) else l.inkSoft.copy(alpha = 0.55f)) }
                }
            }
        }
    }
}

@Composable
private fun Fact(label: String, value: String) = Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
    Text(label, Modifier.weight(1f), look.inkSoft, style = Words.body)
    Text(value, color = look.ink, style = Words.strong, textAlign = TextAlign.End)
}

@Composable
private fun percent(p: Double) = stringResource(R.string.percent_value, (p * 100 + 0.5).toInt())

/** Points, unseen cards and chances. Only in the games where counting is taught. */
@Composable
fun CountingView(t: Coach.Tracker, v: TableView, labels: Labels, score: Boolean, cards: Boolean, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (score) {
            Head(stringResource(R.string.score_title))
            for (p in 0 until v.n) {
                val who = labels.player(p, v.teams)
                Fact(who, if (t.unknownBuried[p] > 0) stringResource(R.string.score_buried, t.visiblePoints[p], t.unknownBuried[p]) else t.visiblePoints[p].toString())
            }
        }
        if (score && cards) Divider()
        if (cards) {
            Head(stringResource(R.string.tracker_title))
            UnseenCards(t, v.trump, labels)
            Column {
                Fact(stringResource(R.string.tracker_hidden_points), t.hiddenPoints.toString())
                if (v.hiddenCard < 0) Fact(stringResource(R.string.tracker_trump_stay), percent(t.trumpStay))
                for (p in 1 until v.n) Fact(
                    stringResource(R.string.tracker_opp, labels.player(p, v.teams)), stringResource(R.string.tracker_opp_values, percent(t.oppTrumpProb[p]), percent(t.oppAceProb[p]), percent(t.oppTenProb[p])),
                )
            }
        }
    }
}
