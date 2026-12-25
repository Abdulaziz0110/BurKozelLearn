package uz.burkozel.pro.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import uz.burkozel.engine.Cards
import uz.burkozel.engine.Coach
import uz.burkozel.engine.Round
import uz.burkozel.pro.R

/** Immutable picture of the table as player 0 sees it. */
data class BoardUi(
    val n: Int,
    val teams: Boolean,
    val hand: List<Int>,
    val handCounts: List<Int>,
    val played: List<Long>,
    val up: List<Boolean>,
    val trickActive: Boolean,
    val winner: Int,
    val turn: Int,
    val over: Boolean,
    val trump: Int,
    val openCard: Int,
    val stockLeft: Int,
    val hiddenCard: Int,
    val hiddenTo: Int,
)

fun boardOf(r: Round, showLastTrick: Boolean = true): BoardUi {
    val showTrick = r.trickActive || (showLastTrick && r.lastWinner >= 0)
    return BoardUi(
        n = r.n,
        teams = r.teams,
        hand = Cards.list(r.hand[0]).sortedWith(compareBy({ if (Cards.suit(it) == r.trump) 1 else 0 }, { Cards.suit(it) }, { Cards.rank(it) })),
        handCounts = (0 until r.n).map { Cards.count(r.hand[it]) },
        played = (0 until r.n).map { if (showTrick) r.played[it] else 0L },
        up = (0 until r.n).map { r.up[it] },
        trickActive = r.trickActive,
        winner = if (!r.trickActive && showTrick) r.lastWinner else -1,
        turn = r.turn,
        over = r.over,
        trump = r.trump,
        openCard = if (r.trumpInStock()) r.stock[r.stockLen - 2] else -1,
        stockLeft = r.stockLeft(),
        hiddenCard = if (r.hDrawn) r.hCard else -1,
        hiddenTo = r.trumpChanger,
    )
}

@Composable
fun BoardView(
    b: BoardUi,
    labels: Labels,
    selected: Long = 0L,
    highlight: Long = 0L,
    onCard: ((Int) -> Unit)? = null,
) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(TableGreen)
            .padding(8.dp)
    ) {
        // trump and stock
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.trump_label, labels.suitName(b.trump), labels.suit(b.trump)), fontWeight = FontWeight.Bold)
            Spacer(Modifier.weight(1f))
            if (b.openCard >= 0) {
                PlayingCard(b.openCard, labels, Modifier.width(30.dp))
                Spacer(Modifier.width(4.dp))
            }
            if (b.stockLeft > 0) {
                Text(stringResource(R.string.stock_left, b.stockLeft), fontSize = 13.sp)
            } else if (b.hiddenCard >= 0) {
                Text(stringResource(R.string.hidden_was, labels.card(b.hiddenCard), labels.player(b.hiddenTo, b.teams)), fontSize = 12.sp)
            }
        }
        Spacer(Modifier.height(6.dp))
        // opponents
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            for (p in 1 until b.n) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        labels.player(p, b.teams),
                        fontSize = 13.sp,
                        color = if (b.turn == p && !b.over) Gold else MaterialTheme.colorScheme.onSurface,
                        fontWeight = if (b.turn == p && !b.over) FontWeight.Bold else FontWeight.Normal,
                    )
                    BackRow(b.handCounts[p], 24)
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        // trick
        Column(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 70.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(TableDark)
                .padding(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            var any = false
            for (p in 0 until b.n) {
                if (b.played[p] == 0L) continue
                any = true
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(labels.player(p, b.teams), fontSize = 12.sp, modifier = Modifier.width(64.dp))
                    if (b.up[p] || p == 0) {
                        CardRow(b.played[p], labels, 34, dim = !b.up[p])
                    } else {
                        Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                            repeat(Cards.count(b.played[p])) { CardBack(Modifier.width(34.dp)) }
                        }
                    }
                    if (!b.up[p]) {
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.face_down), fontSize = 11.sp)
                    }
                }
            }
            if (!any) Text(stringResource(R.string.table_empty), fontSize = 12.sp)
            if (b.winner >= 0) {
                Text(stringResource(R.string.trick_taken_by, labels.player(b.winner, b.teams)), color = Gold, fontSize = 13.sp)
            }
        }
        Spacer(Modifier.height(10.dp))
        // my hand
        Text(
            labels.player(0, b.teams),
            fontSize = 13.sp,
            color = if (b.turn == 0 && !b.over) Gold else MaterialTheme.colorScheme.onSurface,
            fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            for (c in b.hand) {
                Box(Modifier.weight(1f)) {
                    PlayingCard(
                        c, labels, Modifier.fillMaxWidth(),
                        selected = Cards.has(selected, c),
                        highlight = Cards.has(highlight, c),
                        onClick = if (onCard != null) ({ onCard(c) }) else null,
                    )
                }
            }
            repeat(5 - b.hand.size) { Spacer(Modifier.weight(1f)) }
        }
    }
}

/** Card counting panel: unseen cards and probabilities. */
@Composable
fun TrackerView(t: Coach.Tracker, b: BoardUi, labels: Labels) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(stringResource(R.string.tracker_title), fontWeight = FontWeight.Bold, color = Gold)
        for (s in 0 until 4) {
            val ranks = Cards.list(t.unseenBySuit[s]).sortedByDescending { it }.joinToString(" ") { labels.rank(it) }
            val line = if (ranks.isEmpty()) stringResource(R.string.dash) else ranks
            val trumpMark = if (s == b.trump) stringResource(R.string.trump_mark) else ""
            Text(stringResource(R.string.tracker_suit_line, labels.suit(s), line, trumpMark), fontSize = 13.sp)
        }
        Text(stringResource(R.string.tracker_hidden_points, t.hiddenPoints), fontSize = 13.sp)
        if (b.hiddenCard < 0) Text(stringResource(R.string.tracker_trump_stay, (t.trumpStay * 100 + 0.5).toInt()), fontSize = 13.sp)
        for (p in 1 until b.n) {
            Text(
                stringResource(
                    R.string.tracker_opp_line,
                    labels.player(p, b.teams),
                    (t.oppTrumpProb[p] * 100 + 0.5).toInt(),
                    (t.oppAceProb[p] * 100 + 0.5).toInt(),
                    (t.oppTenProb[p] * 100 + 0.5).toInt(),
                ),
                fontSize = 13.sp,
            )
        }
    }
}

/** Points per player as the viewer sees them. */
@Composable
fun ScoreView(t: Coach.Tracker, b: BoardUi, labels: Labels) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(8.dp),
    ) {
        Text(stringResource(R.string.score_title), fontWeight = FontWeight.Bold, color = Gold)
        for (p in 0 until b.n) {
            val line = if (t.unknownBuried[p] > 0) {
                stringResource(R.string.score_line_buried, labels.player(p, b.teams), t.visiblePoints[p], t.unknownBuried[p])
            } else {
                stringResource(R.string.score_line, labels.player(p, b.teams), t.visiblePoints[p])
            }
            Text(line, fontSize = 13.sp)
        }
    }
}
