package uz.burkozel.pro.ui.parts

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import uz.burkozel.pro.R
import uz.burkozel.pro.ui.look.Corners
import uz.burkozel.pro.ui.look.GoatPicture
import uz.burkozel.pro.ui.look.Words
import uz.burkozel.pro.ui.look.look
import uz.burkozel.pro.ui.look.paper

/** One side of the penalty sheet. */
data class Side(val name: String, val total: Int, val points: Int = 0, val penalty: Int = 0, val seen: Int = -1)

/** Narrow piece of the notebook above the table: a goat grows for everybody who collects penalties. */
@Composable
fun ScoreStrip(sides: List<Side>, modifier: Modifier = Modifier, limit: Int = 12, goat: Boolean = true) {
    val l = look
    Row(modifier.clip(Corners.small).paper(l).padding(horizontal = 4.dp, vertical = 3.dp), horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
        for (s in sides) {
            val say = stringResource(if (goat) R.string.score_say else R.string.score_other, s.name, s.total)
            Row(Modifier.weight(1f).semantics(mergeDescendants = true) { contentDescription = say }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                if (goat && sides.size <= 2) GoatPicture(s.total, l.pen, Modifier.size(40.dp, 32.dp), l.line, stroke = 6.5f)
                Column(Modifier.weight(1f, fill = false).padding(start = 5.dp)) {
                    Text(s.name, color = l.ink, style = Words.tiny, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(s.total.toString().replace('-', '−'), color = l.pen, style = Words.pen.copy(lineHeight = 22.sp), maxLines = 1)
                        if (!goat && sides.size <= 3) Text(" / $limit", color = l.inkSoft, style = Words.tiny, maxLines = 1)
                    }
                }
            }
        }
    }
}

/** Page of the notebook after a round. The new parts of the goat are drawn while the player looks. */
@Composable
fun ColumnScope.RoundPage(small: String, title: String, sides: List<Side>, note: String = "") {
    val l = look
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(small, color = l.inkSoft, style = Words.small)
        Text(title, color = l.ink, style = Words.title, textAlign = TextAlign.Center)
        if (note.isNotEmpty()) Text(note, Modifier.padding(top = 4.dp), l.anorText, style = Words.strong, textAlign = TextAlign.Center)
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        sides.forEachIndexed { i, s ->
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Line(s.name, Words.strong, l.ink)
                Line(stringResource(R.string.points, s.points), Words.small, l.inkSoft)
                if (s.seen >= 0 && s.seen != s.points) Line(stringResource(R.string.points_seen, s.seen), Words.tiny, l.inkSoft)
                val wait = 500 + i * 250
                GoatPicture(s.total, l.pen, Modifier.padding(top = 6.dp).widthIn(max = 150.dp).fillMaxWidth(), l.line, from = s.total - s.penalty, delay = wait)
                Row(Modifier.fitWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                    if (s.penalty > 0) Stamp(wait) { Text("+${s.penalty}", color = l.pen, style = Words.pen.copy(fontSize = 34.sp, lineHeight = 36.sp)) }
                    Text(stringResource(R.string.of_twelve, s.total), color = l.ink, style = Words.name)
                }
            }
        }
    }
}

/** Something written at a certain moment. */
@Composable
private fun Stamp(wait: Int, content: @Composable () -> Unit) {
    val a = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        delay(wait.toLong())
        a.animateTo(1f, spring(0.45f, 300f))
    }
    Box(Modifier.graphicsLayer { alpha = a.value.coerceIn(0f, 1f); scaleX = 0.5f + a.value / 2; scaleY = 0.5f + a.value / 2; rotationZ = -8f }) { content() }
}

/** A number of small texts that can be touched, for example quick words to a friend. */
@Composable
fun QuickWords(words: List<String>, onPick: (Int) -> Unit) {
    val l = look
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        words.chunked(2).forEachIndexed { r, two ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                two.forEachIndexed { k, w ->
                    Box(Modifier.weight(1f).heightIn(min = 52.dp).clip(Corners.medium).background(l.soft).clickable { onPick(r * 2 + k) }.padding(horizontal = 10.dp), contentAlignment = Alignment.Center) {
                        Line(w, Words.name, l.ink)
                    }
                }
            }
        }
    }
}
