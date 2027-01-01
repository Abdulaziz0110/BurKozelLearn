package uz.burkozel.pro.ui.table

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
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
import androidx.compose.ui.geometry.Offset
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
import uz.burkozel.engine.Cards
import uz.burkozel.pro.R
import uz.burkozel.pro.ui.LocalApp
import uz.burkozel.pro.ui.look.LocalCardArt
import uz.burkozel.pro.ui.look.SuitSign
import uz.burkozel.pro.ui.look.Velvet
import uz.burkozel.pro.ui.look.Words
import uz.burkozel.pro.ui.look.look
import uz.burkozel.pro.ui.look.suitColor
import uz.burkozel.pro.ui.parts.Labels
import uz.burkozel.pro.ui.parts.Line
import uz.burkozel.pro.ui.parts.Pic
import kotlin.math.roundToInt

/** Someone sitting at the table. */
data class Seat(val name: String, val turn: Boolean = false, val away: Boolean = false, val bot: Boolean = false)

/**
 * The velvet table with moving cards.
 * [selected] cards are lifted, [highlight] cards are framed, [onCard] is null while the player may not touch anything.
 */
@Composable
fun TableScene(
    feed: TableFeed?,
    controller: TableController,
    labels: Labels,
    seats: List<Seat>,
    modifier: Modifier = Modifier,
    selected: Long = 0L,
    highlight: Long = 0L,
    onCard: ((Int) -> Unit)? = null,
) {
    val current by rememberUpdatedState(feed)
    LaunchedEffect(controller) { snapshotFlow { Pair(current, controller.geometry) }.collect { (f, g) -> if (f != null && g != null) controller.follow(f) } }
    LaunchedEffect(controller, selected, controller.idle) { controller.select(selected) }
    BoxWithConstraints(modifier.clipToBounds().velvet()) {
        val n = feed?.view?.n ?: seats.size.coerceAtLeast(2)
        val g = remember(maxWidth, maxHeight, n) { TableGeometry(maxWidth.value, maxHeight.value, n) }
        SideEffect {
            if (controller.geometry != g) controller.geometry = g
            controller.told = feed?.events?.lastOrNull()?.id ?: -1
        }
        if (feed != null) {
            Stock(controller, g, labels)
            Piles(controller, g)
        }
        for (p in 1 until n) seats.getOrNull(p)?.let { Name(it, g, p) }
        for (node in controller.nodes) key(node.id) { MovingCard(node, g, labels, node.face >= 0 && Cards.has(highlight, node.face), selected, onCard) }
        BannerView(controller.banner, g, labels, seats)
    }
}

/** A controller with the sounds and the speed the user has chosen. */
@Composable
fun rememberTable(): TableController {
    val app = LocalApp.current
    val options by app.prefs.options.collectAsStateWithLifecycle()
    val c = remember { TableController(app.sounds::play) }
    SideEffect { c.tempo = options.tempo }
    return c
}

/** Velvet with a woven border. */
internal fun Modifier.velvet() = drawBehind {
    drawRect(Velvet.base)
    val c = Offset(size.width / 2, size.height * 0.47f)
    val r = size.width * 0.41f
    val w = 1.6.dp.toPx()
    for (k in 0 until 3) drawCircle(Velvet.thread, r - k * 7.dp.toPx(), c, style = Stroke(if (k == 1) w * 2.4f else w))
    // petals of a suzani flower
    val petals = 16
    for (i in 0 until petals) {
        val a = Math.PI * 2 * i / petals
        val p = Offset(c.x + (Math.cos(a) * (r + 15.dp.toPx())).toFloat(), c.y + (Math.sin(a) * (r + 15.dp.toPx())).toFloat())
        drawCircle(Velvet.thread, 4.5.dp.toPx(), p)
        val q = Offset(c.x + (Math.cos(a) * r * 0.62).toFloat(), c.y + (Math.sin(a) * r * 0.62).toFloat())
        drawCircle(Velvet.thread, 3.dp.toPx(), q, style = Stroke(w))
    }
}

@Composable
private fun MovingCard(node: CardNode, g: TableGeometry, labels: Labels, framed: Boolean, selected: Long, onCard: ((Int) -> Unit)?) {
    val art = LocalCardArt.current
    val density = LocalDensity.current
    val gold = look.saffron
    val face = node.face
    val px = with(density) { (g.width * 1.2f).dp.toPx() }.roundToInt()
    val isUp = face >= 0 && Cards.has(selected, face)
    val name = if (face >= 0) labels.speak(face) else ""
    var m = Modifier
        .offset(0.dp, 0.dp)
        .zIndex(node.z)
        .size(g.width.dp, g.height.dp)
        .graphicsLayer {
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
    if (node.inHand && face >= 0) {
        m = m.semantics { contentDescription = name; this.selected = isUp }
        if (onCard != null) m = m.clickable(remember { MutableInteractionSource() }, null) { onCard(face) }
    }
    Box(m.drawBehind {
        val open = node.flip.value >= 0.5f && face >= 0
        drawImage(art.picture(if (open) face else -1, px), dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()), filterQuality = FilterQuality.Medium)
        val advice = framed && node.inHand && !isUp
        if (advice || node.best || isUp && node.inHand) {
            val w = (if (node.best) 2.6.dp else 3.4.dp).toPx()
            drawRoundRect(if (advice) ADVICE else gold, Offset(w / 2, w / 2), androidx.compose.ui.geometry.Size(size.width - w, size.height - w), androidx.compose.ui.geometry.CornerRadius(size.width * 0.085f), style = Stroke(w))
        }
    })
}

/** Frame of a card the coach recommends. */
private val ADVICE = Color(0xFF1E9E5A)

@Composable
private fun StillBack(p: Pose, g: TableGeometry, dx: Float, dy: Float, z: Float) {
    val art = LocalCardArt.current
    val px = with(LocalDensity.current) { (g.width * 1.2f).dp.toPx() }.roundToInt()
    Box(
        Modifier.zIndex(z).size(g.width.dp, g.height.dp).graphicsLayer {
            translationX = (p.x + dx - g.width / 2).dp.toPx()
            translationY = (p.y + dy - g.height / 2).dp.toPx()
            rotationZ = p.turn
            scaleX = p.size
            scaleY = p.size
        }.drawBehind { drawImage(art.picture(-1, px), dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()), filterQuality = FilterQuality.Medium) }
    )
}

/** The stock, its number and the sign of the trump. */
@Composable
private fun Stock(c: TableController, g: TableGeometry, labels: Labels) {
    if (c.lastHidden) StillBack(g.last, g, -2f, 2f, 0f)
    val layers = when { c.stock <= 0 -> 0; c.stock < 6 -> 1; c.stock < 14 -> 2; else -> 3 }
    for (i in 0 until layers) StillBack(g.stock, g, i * -1.4f, i * -1.6f, 2f + i * 0.1f)
    val left = c.stock + (if (c.lastHidden) 1 else 0) + (if (c.nodes.any { it.z == 1f && !it.inHand }) 1 else 0)
    val half = g.height * g.stock.size / 2
    val sign = 34f
    val what = stringResource(R.string.trump_is, labels.suitName(c.trump))
    Box(
        Modifier.zIndex(3f).offset((g.stock.x - sign / 2).dp, (g.stock.y - half - sign - 8).dp).size(sign.dp)
            .background(Color.White, CircleShape).padding(7.dp).semantics { contentDescription = what },
        contentAlignment = Alignment.Center,
    ) { SuitSign(c.trump) }
    if (left > 0) Box(Modifier.zIndex(3f).offset((g.stock.x - 26).dp, (g.stock.y + half + 4).dp).size(52.dp, 20.dp), contentAlignment = Alignment.Center) {
        Line(stringResource(R.string.stock_count, left), Words.tiny, Velvet.text)
    }
}

@Composable
private fun Piles(c: TableController, g: TableGeometry) {
    for (p in 0 until g.n) {
        if (p > 0 && g.n > 2 || c.piles[p] == 0) continue
        val at = g.pile(p)
        for (i in 0..minOf(2, c.piles[p] / 6)) StillBack(at, g, i * 1.3f, i * -1.3f, 4f + i * 0.1f)
    }
}

@Composable
private fun Name(s: Seat, g: TableGeometry, p: Int) {
    val (x, y) = g.seat(p)
    val gold = look.saffron
    val beat = if (s.turn) {
        val t = rememberInfiniteTransition(label = "turn")
        val v by t.animateFloat(0.35f, 1f, infiniteRepeatable(tween(650), RepeatMode.Reverse), label = "turn")
        v
    } else 1f
    val width = if (g.n == 2) g.w / 2 - g.width * 1.05f else g.w / (g.n - 1) - 8
    val left = if (g.n == 2) 10f else x - width / 2
    val top = if (g.n == 2) y - 15 else y + g.height * 0.44f / 2 + 3
    Row(
        Modifier.zIndex(30f).offset(left.dp, top.dp).size(width.dp, if (g.n == 2) 30.dp else 22.dp),
        horizontalArrangement = if (g.n == 2) Arrangement.Start else Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
    ) {
        if (s.bot) Pic(R.drawable.ic_robot, 15.dp, if (s.turn) gold else Velvet.textSoft, Modifier.graphicsLayer { alpha = beat })
        else Box(Modifier.size(9.dp).graphicsLayer { alpha = beat }.background(if (s.away) Velvet.textSoft.copy(alpha = 0.4f) else if (s.turn) gold else Velvet.thread, CircleShape))
        Text(s.name, Modifier.padding(start = 6.dp), color = if (s.turn) gold else Velvet.text, style = if (g.n == 2) Words.strong else Words.tiny, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun BannerView(b: Banner?, g: TableGeometry, labels: Labels, seats: List<Seat>) {
    var last by remember { mutableStateOf(b) }
    SideEffect { if (b != null) last = b }
    AnimatedVisibility(
        b != null, Modifier.zIndex(90f).offset(0.dp, (g.stage.y + (if (last is Banner.Trump) g.height * 0.88f else -g.height * 1.35f)).dp),
        enter = scaleIn(spring(0.5f, 380f), 0.4f) + fadeIn(), exit = scaleOut(tween(160), 0.8f) + fadeOut(tween(160)),
    ) {
        Box(Modifier.size(g.w.dp, 56.dp), contentAlignment = Alignment.Center) {
            val x = last
            val shape = RoundedCornerShape(12.dp)
            Row(
                Modifier.background(Color.White, shape).border(2.dp, look.saffron, shape).padding(horizontal = 18.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp),
            ) {
                val ink = Color(0xFF1C1B22)
                when (x) {
                    is Banner.Trump -> {
                        Text(stringResource(R.string.banner_trump), color = ink, style = Words.head)
                        SuitSign(x.suit, Modifier.size(24.dp))
                        Text(labels.suitName(x.suit), color = suitColor(x.suit), style = Words.head)
                    }
                    is Banner.Bura -> Text(stringResource(R.string.banner_bura, seats.getOrNull(x.player)?.name ?: ""), color = ink, style = Words.title)
                    is Banner.Swap -> Text(stringResource(R.string.banner_swap, seats.getOrNull(x.player)?.name ?: ""), color = ink, style = Words.head)
                    null -> Unit
                }
            }
        }
    }
}

