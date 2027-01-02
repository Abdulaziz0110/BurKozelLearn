package uz.burkozel.pro.ui.board

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import uz.burkozel.games.Kind
import uz.burkozel.games.Pack
import uz.burkozel.games.Say
import uz.burkozel.pro.R
import uz.burkozel.pro.ui.LocalApp
import uz.burkozel.pro.ui.look.CardInk
import uz.burkozel.pro.ui.look.LocalCardArt
import uz.burkozel.pro.ui.look.SuitSign
import uz.burkozel.pro.ui.look.Velvet
import uz.burkozel.pro.ui.look.Words
import uz.burkozel.pro.ui.look.look
import uz.burkozel.pro.ui.look.suitColor
import uz.burkozel.pro.ui.parts.Labels
import uz.burkozel.pro.ui.parts.Line
import uz.burkozel.pro.ui.parts.Pic
import uz.burkozel.pro.ui.table.CardNode
import uz.burkozel.pro.ui.table.Pose
import uz.burkozel.pro.ui.table.Seat
import uz.burkozel.pro.ui.table.velvet
import kotlin.math.roundToInt

@Composable
fun rememberBoard(): BoardController {
    val app = LocalApp.current
    val options by app.prefs.options.collectAsStateWithLifecycle()
    val c = remember { BoardController(app.sounds::play) }
    SideEffect { c.tempo = options.tempo }
    return c
}

/**
 * The velvet table of the common games. [usable] cards can be played now, the others are a little darker; null = no difference is shown.
 */
@Composable
fun BoardScene(
    feed: BoardFeed?, controller: BoardController, labels: Labels, seats: List<Seat>, modifier: Modifier = Modifier,
    selected: Long = 0L, highlight: Long = 0L, usable: Long? = null, onCard: ((Int) -> Unit)? = null,
) {
    val current by rememberUpdatedState(feed)
    LaunchedEffect(controller) { snapshotFlow { Pair(current, controller.plan) }.collect { (f, g) -> if (f != null && g != null) controller.follow(f) } }
    LaunchedEffect(controller, selected, controller.idle) { controller.select(selected) }
    BoxWithConstraints(modifier.clipToBounds().velvet()) {
        val b = feed?.board ?: return@BoxWithConstraints
        val g = remember(maxWidth, maxHeight, b.n, b.kind) { Plan(maxWidth.value, maxHeight.value, b.n, b.kind) }
        SideEffect {
            if (controller.plan != g) controller.plan = g
            controller.told = feed.events.lastOrNull()?.id ?: -1
        }
        val mine = controller.counts[0]
        if (b.kind == Kind.NINE) Columns(g, mine)
        Stock(controller, g, b.kind, mine, labels)
        if (controller.heap > 0 && b.kind == Kind.DURAK) for (i in 0..minOf(2, controller.heap / 10)) Back(g.heap(mine).let { it.copy(turn = it.turn - i * 9) }, g, 0.5f + i * 0.1f)
        if (b.kind == Kind.PIRRA && controller.piles[0] > 0) {
            val at = g.pile(0, mine)
            for (i in 0..minOf(2, controller.piles[0] / 8)) Back(at.copy(x = at.x - i * 1.5f, y = at.y - i * 1.5f), g, 2f + i * 0.1f)
            Number(controller.piles[0], at, g, 5f)
        }
        for (p in 1 until b.n) seats.getOrNull(p)?.let { Other(it, controller, g, p, b.kind) }
        for (node in controller.nodes) key(node.id) { Moving(node, g, labels, node.face >= 0 && Pack.has(highlight, node.face), selected, usable, onCard) }
        if (b.kind == Kind.ISHON && b.info[0] > 0 && !b.over) Claim(b.info[1], labels.value(b.info[0]), g, mine)
        WordView(controller.word, g, labels, seats, mine)
    }
}

/** Empty places of the four suits. */
@Composable
private fun Columns(g: Plan, mine: Int) {
    for (s in 0 until 4) {
        val p = g.table(s * 9 + 3, 0, 36, mine)
        Box(
            Modifier.zIndex(0.2f).offset((p.x - g.width * p.size / 2).dp, (p.y - g.height * p.size / 2).dp).size((g.width * p.size).dp, (g.height * p.size).dp).border(1.5.dp, Velvet.textSoft.copy(alpha = 0.5f), RoundedCornerShape(7.dp)),
            contentAlignment = Alignment.Center,
        ) { Box(Modifier.size(30.dp).background(Velvet.textSoft, CircleShape).padding(6.dp)) { SuitSign(s) } }
    }
}

@Composable
private fun Back(p: Pose, g: Plan, z: Float) {
    val art = LocalCardArt.current
    val px = with(LocalDensity.current) { (g.width * 1.2f).dp.toPx() }.roundToInt()
    Box(
        Modifier.zIndex(z).size(g.width.dp, g.height.dp).graphicsLayer {
            translationX = (p.x - g.width / 2).dp.toPx()
            translationY = (p.y - g.height / 2).dp.toPx()
            rotationZ = p.turn
            scaleX = p.size
            scaleY = p.size
        }.drawBehind { drawImage(art.picture(-1, px), dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()), filterQuality = FilterQuality.Medium) },
    )
}

/** Small number under a heap of cards. */
@Composable
private fun Number(n: Int, at: Pose, g: Plan, z: Float) = Box(
    Modifier.zIndex(z).offset((at.x - 20).dp, (at.y - 11).dp).size(40.dp, 22.dp), contentAlignment = Alignment.Center,
) { Box(Modifier.background(Color.White, RoundedCornerShape(7.dp)).padding(horizontal = 6.dp, vertical = 1.dp)) { Line(n.toString(), Words.tiny, CardInk) } }

@Composable
private fun Stock(c: BoardController, g: Plan, kind: Kind, mine: Int, labels: Labels) {
    val at = g.stock(mine)
    val left = c.stock
    for (i in 0 until (if (left <= 0) 0 else if (left < 6) 1 else if (left < 14) 2 else 3)) Back(at.copy(x = at.x - i * 1.5f, y = at.y - i * 1.6f), g, 2f + i * 0.1f)
    if (left > 0) Number(left + if (kind == Kind.DURAK) 1 else 0, at, g, 4f)
    if (c.sign in 0..3) {
        val half = g.height * at.size / 2
        val what = stringResource(if (kind == Kind.DURAK) R.string.trump_is else R.string.suit_is, labels.suitName(c.sign))
        val x = if (kind == Kind.O108) g.w - 34f else at.x
        val y = if (kind == Kind.O108) at.y else at.y - half - 24f
        val d = if (kind == Kind.O108) 46f else 34f
        AnimatedContent(c.sign, Modifier.zIndex(6f).offset((x - d / 2).dp, (y - d / 2).dp), transitionSpec = { scaleIn(spring(0.45f, 420f), 0.3f) + fadeIn() togetherWith fadeOut(tween(90)) }, label = "sign") {
            Box(Modifier.size(d.dp).background(Color.White, CircleShape).padding((d * 0.2f).dp).semantics { contentDescription = what }, contentAlignment = Alignment.Center) { SuitSign(it) }
        }
    }
}

/** Another player: backs of his cards, their number and his name. */
@Composable
private fun Other(s: Seat, c: BoardController, g: Plan, p: Int, kind: Kind) {
    val (x, y) = g.seat(p)
    val n = c.counts[p]
    val few = minOf(n, 7)
    for (k in 0 until few) {
        val off = k - (few - 1) / 2f
        Back(Pose(x + off * g.width * g.small * 0.3f, y - off * off * 0.6f, -off * 5f, g.small), g, 10f + k * 0.1f)
    }
    val gold = look.saffron
    val beat = if (s.turn) {
        val t = rememberInfiniteTransition(label = "turn")
        val v by t.animateFloat(0.35f, 1f, infiniteRepeatable(tween(650), RepeatMode.Reverse), label = "turn")
        v
    } else 1f
    val wide = g.w / (g.n - 1).coerceAtLeast(2) - 8
    Row(
        Modifier.zIndex(30f).offset((x - wide / 2).coerceIn(0f, g.w - wide).dp, (y + g.height * g.small / 2 + 2).dp).size(wide.dp, 22.dp),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
    ) {
        if (s.bot) Pic(R.drawable.ic_robot, 15.dp, if (s.turn) gold else Velvet.textSoft, Modifier.graphicsLayer { alpha = beat })
        else Box(Modifier.size(9.dp).graphicsLayer { alpha = beat }.background(if (s.away) Velvet.textSoft.copy(alpha = 0.4f) else if (s.turn) gold else Velvet.textSoft, CircleShape))
        Text(s.name, Modifier.padding(start = 5.dp).weight(1f, fill = false), if (s.turn) gold else Velvet.text, style = Words.tiny, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(if (kind != Kind.PIRRA) n.toString() else if (g.n > 2) c.piles[p].toString() else stringResource(R.string.taken_cards, c.piles[p]), Modifier.padding(start = 6.dp), Velvet.textSoft, style = Words.tiny, maxLines = 1)
    }
}

/** What has been said about the last cards. */
@Composable
private fun Claim(count: Int, name: String, g: Plan, mine: Int) {
    val p = g.table(0, 0, 1, mine)
    Box(Modifier.zIndex(250f).offset(0.dp, (p.y - g.height * 0.43f - 46).coerceAtLeast(g.top).dp).size(g.w.dp, 40.dp), contentAlignment = Alignment.Center) {
        Box(Modifier.background(Color.White, RoundedCornerShape(12.dp)).border(2.dp, look.saffron, RoundedCornerShape(12.dp)).padding(horizontal = 16.dp, vertical = 5.dp)) {
            Text(stringResource(R.string.claim, count, name), color = CardInk, style = Words.title)
        }
    }
}

@Composable
private fun Moving(node: CardNode, g: Plan, labels: Labels, framed: Boolean, selected: Long, usable: Long?, onCard: ((Int) -> Unit)?) {
    val art = LocalCardArt.current
    val gold = look.saffron
    val face = node.face
    val px = with(LocalDensity.current) { (g.width * 1.2f).dp.toPx() }.roundToInt()
    val isUp = face >= 0 && Pack.has(selected, face)
    val name = if (face >= 0) labels.speak(face) else ""
    val dim = node.inHand && face >= 0 && usable != null && !Pack.has(usable, face)
    var m = Modifier.zIndex(node.z).size(g.width.dp, g.height.dp).graphicsLayer {
        val s = node.size.value
        translationX = (node.x.value - g.width / 2).dp.toPx()
        translationY = (node.y.value - g.height / 2 - node.lift.value * g.height * 0.17f).dp.toPx()
        rotationZ = node.turn.value
        val f = node.flip.value
        rotationY = if (f < 0.5f) f * 180f else (f - 1f) * 180f
        cameraDistance = 14f
        scaleX = s
        scaleY = s
        shadowElevation = (2f + 7f * node.lift.value).dp.toPx()
        shape = RoundedCornerShape(9)
    }
    if (face >= 0 && node.flip.targetValue >= 0.5f) {
        m = m.semantics { contentDescription = name; if (node.inHand) this.selected = isUp }
        if (onCard != null) m = m.clickable(remember { MutableInteractionSource() }, null) { onCard(face) }
    }
    Box(m.drawBehind {
        val open = node.flip.value >= 0.5f && face >= 0
        drawImage(art.picture(if (open) face else -1, px), dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()), filterQuality = FilterQuality.Medium)
        val corner = CornerRadius(size.width * 0.085f)
        if (dim) drawRoundRect(Color(0xFF3A0A19), Offset.Zero, size, corner, alpha = 0.38f)
        if (framed || node.best || isUp) {
            val w = 3.2.dp.toPx()
            drawRoundRect(if (framed && !isUp) ADVICE else gold, Offset(w / 2, w / 2), Size(size.width - w, size.height - w), corner, style = Stroke(w))
        }
    })
}

private val ADVICE = Color(0xFF1E9E5A)

/** Text of something said at the table. */
@Composable
fun said(w: Word, labels: Labels, name: String): String = when (w.note) {
    Say.PASS -> stringResource(R.string.say_pass, name)
    Say.TAKE -> stringResource(R.string.say_take, name)
    Say.BEATEN -> stringResource(R.string.say_beaten)
    Say.SUIT -> stringResource(R.string.say_suit, labels.suitName(w.arg))
    Say.SKIP -> if (w.arg > 0) stringResource(R.string.say_draw, name, w.arg) else stringResource(R.string.say_skip, name)
    Say.CLAIM -> stringResource(R.string.say_claim, name, w.arg % 10, labels.value(w.arg / 10))
    Say.LIAR -> stringResource(R.string.say_liar, name)
    Say.HONEST -> stringResource(R.string.say_honest, name)
    Say.DOUBT -> stringResource(R.string.say_doubt, name)
    Say.FOUR -> stringResource(R.string.say_four, name, labels.value(w.arg))
    Say.CLEAN -> stringResource(R.string.say_clean, name)
    Say.PUSH -> stringResource(R.string.say_push, name)
    else -> ""
}

@Composable
private fun WordView(w: Word?, g: Plan, labels: Labels, seats: List<Seat>, mine: Int) {
    var last by remember { mutableStateOf(w) }
    SideEffect { if (w != null) last = w }
    val p = g.stock(mine)
    AnimatedVisibility(
        w != null, Modifier.zIndex(500f).offset(0.dp, (p.y - 30).dp.coerceAtLeast(g.top.dp)),
        enter = scaleIn(spring(0.55f, 420f), 0.5f) + fadeIn(), exit = scaleOut(tween(140), 0.85f) + fadeOut(tween(140)),
    ) {
        Box(Modifier.size(g.w.dp, 60.dp), contentAlignment = Alignment.Center) {
            val x = last ?: return@Box
            val shape = RoundedCornerShape(12.dp)
            Row(Modifier.padding(horizontal = 12.dp).background(Color.White, shape).border(2.dp, look.saffron, shape).padding(horizontal = 16.dp, vertical = 9.dp), Arrangement.spacedBy(9.dp), Alignment.CenterVertically) {
                if (x.note == Say.SUIT && x.arg in 0..3) SuitSign(x.arg, Modifier.size(24.dp))
                Line(said(x, labels, seats.getOrNull(x.seat)?.name.orEmpty()), Words.head, if (x.note == Say.SUIT && x.arg in 0..3) suitColor(x.arg) else CardInk, Modifier.weight(1f, fill = false))
            }
        }
    }
}
