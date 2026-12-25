package uz.burkozel.pro.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import uz.burkozel.engine.Cards
import uz.burkozel.pro.R
import java.util.Locale

val TableGreen = Color(0xFF1B5E20)
val TableDark = Color(0xFF0F2E14)
val Gold = Color(0xFFFFD54F)
val SoftGold = Color(0xFFFFF59D)
val CardRed = Color(0xFFC62828)
val CardBlack = Color(0xFF212121)
val GoodGreen = Color(0xFF81C784)
val BadRed = Color(0xFFEF9A9A)

private val Scheme = darkColorScheme(
    primary = Gold,
    onPrimary = Color(0xFF2E2400),
    secondary = Color(0xFFA5D6A7),
    onSecondary = Color(0xFF0B2E0F),
    background = TableDark,
    onBackground = Color.White,
    surface = Color(0xFF173D1C),
    onSurface = Color.White,
    surfaceVariant = Color(0xFF24502A),
    onSurfaceVariant = Color(0xFFDCEDC8),
)

@Composable
fun BurkozelTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = Scheme, content = content)
}

/** Resolved card and player labels, usable from plain (non-composable) code such as click handlers. */
class Labels(
    private val ranks: Array<String>,
    private val suits: Array<String>,
    private val suitNames: Array<String>,
    private val players: Array<String>,
    private val partner: String,
) {
    fun card(c: Int): String = ranks[Cards.rank(c)] + suits[Cards.suit(c)]
    fun rank(c: Int): String = ranks[Cards.rank(c)]
    fun cards(m: Long): String = Cards.list(m).sortedByDescending { it }.joinToString(", ") { card(it) }
    fun suit(s: Int): String = suits[s]
    fun suitName(s: Int): String = suitNames[s]
    fun player(p: Int, teams: Boolean): String = if (teams && p == 2) partner else players[p]
}

@Composable
fun rememberLabels(): Labels {
    val ranks = stringArrayResource(R.array.rank_labels)
    val suits = stringArrayResource(R.array.suit_symbols)
    val names = stringArrayResource(R.array.suit_names)
    val players = stringArrayResource(R.array.player_names)
    val partner = stringResource(R.string.partner_name)
    return remember(ranks, suits, names, players, partner) { Labels(ranks, suits, names, players, partner) }
}

fun fmt1(v: Double): String = String.format(Locale.US, "%.1f", v)

fun suitColor(c: Int): Color = if (Cards.suit(c) >= 2) CardRed else CardBlack

@Composable
fun PlayingCard(
    card: Int,
    labels: Labels,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    highlight: Boolean = false,
    dim: Boolean = false,
    onClick: (() -> Unit)? = null,
) {
    val border = when {
        selected -> Gold
        highlight -> Color(0xFF66BB6A)
        else -> Color(0xFF9E9E9E)
    }
    val bg = if (highlight) Color(0xFFE8F5E9) else Color.White
    var m = modifier
        .offset(y = if (selected) (-10).dp else 0.dp)
        .aspectRatio(0.68f)
        .clip(RoundedCornerShape(6.dp))
        .background(bg)
        .border(if (selected || highlight) 3.dp else 1.dp, border, RoundedCornerShape(6.dp))
    if (dim) m = m.alpha(0.55f)
    if (onClick != null) m = m.clickable(onClick = onClick)
    BoxWithConstraints(m) {
        val w = maxWidth.value
        val color = suitColor(card)
        Text(
            labels.rank(card),
            color = color,
            fontSize = (w * 0.30f).sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(start = 4.dp, top = 2.dp),
        )
        Text(
            labels.suit(Cards.suit(card)),
            color = color,
            fontSize = (w * 0.48f).sp,
            modifier = Modifier.align(Alignment.Center).offset(y = (w * 0.12f).dp),
        )
    }
}

@Composable
fun CardBack(modifier: Modifier = Modifier) {
    Box(
        modifier
            .aspectRatio(0.68f)
            .clip(RoundedCornerShape(6.dp))
            .background(Color(0xFF1A237E))
            .border(1.dp, Color.White, RoundedCornerShape(6.dp))
            .padding(4.dp)
            .border(1.dp, Color(0xFF7986CB), RoundedCornerShape(4.dp))
    )
}

/** A row of face-up cards with a fixed width per card. */
@Composable
fun CardRow(cards: Long, labels: Labels, cardWidth: Int, modifier: Modifier = Modifier, dim: Boolean = false) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        for (c in Cards.list(cards).sortedByDescending { it }) {
            PlayingCard(c, labels, Modifier.width(cardWidth.dp), dim = dim)
        }
    }
}

/** Overlapping card backs (each next card shifted by half a card). */
@Composable
fun BackRow(count: Int, cardWidth: Int, modifier: Modifier = Modifier) {
    Box(modifier) {
        repeat(count) { i ->
            CardBack(
                Modifier
                    .padding(start = (i * cardWidth / 2).dp)
                    .width(cardWidth.dp)
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BackTopBar(title: String, onBack: () -> Unit) {
    TopAppBar(
        title = { Text(title, maxLines = 1) },
        navigationIcon = {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
            }
        },
        colors = TopAppBarDefaults.topAppBarColors(containerColor = TableDark),
    )
}

/** Digits pad for numeric answers. */
@Composable
fun Keypad(value: String, onValue: (String) -> Unit, onSubmit: () -> Unit) {
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            if (value.isEmpty()) stringResource(R.string.answer_placeholder) else value,
            fontSize = 28.sp,
            fontWeight = FontWeight.Bold,
            color = Gold,
        )
        Spacer(Modifier.height(6.dp))
        val rows = listOf(listOf("1", "2", "3"), listOf("4", "5", "6"), listOf("7", "8", "9"))
        for (row in rows) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for (d in row) {
                    OutlinedButton(onClick = { if (value.length < 3) onValue(value + d) }, modifier = Modifier.weight(1f)) {
                        Text(d, fontSize = 20.sp)
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedButton(onClick = { if (value.isNotEmpty()) onValue(value.dropLast(1)) }, modifier = Modifier.weight(1f)) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.erase))
            }
            OutlinedButton(onClick = { if (value.length < 3) onValue(value + "0") }, modifier = Modifier.weight(1f)) {
                Text("0", fontSize = 20.sp)
            }
            Button(onClick = onSubmit, enabled = value.isNotEmpty(), modifier = Modifier.weight(1f)) {
                Text(stringResource(R.string.answer_ok))
            }
        }
    }
}
