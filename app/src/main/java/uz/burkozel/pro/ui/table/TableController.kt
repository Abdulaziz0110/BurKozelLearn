package uz.burkozel.pro.ui.table

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import uz.burkozel.engine.Cards
import uz.burkozel.engine.Ev
import uz.burkozel.engine.TableView
import uz.burkozel.online.NumberedEv

/** What the table is told: the present position and the numbered events that have led to it. */
data class TableFeed(val key: Int, val view: TableView, val events: List<NumberedEv>)

/** Place of a card: its centre in dp, the turn in degrees and the size relative to a card in the hand. */
data class Pose(val x: Float, val y: Float, val turn: Float, val size: Float)

enum class Snd { DEAL, PLACE, TAKE, PICK, TRUMP, WIN, TURN, REACT, GOAT }

sealed interface Banner {
    data class Trump(val suit: Int, val player: Int) : Banner
    data class Bura(val player: Int) : Banner
    data class Swap(val player: Int) : Banner
}

@Stable
class CardNode(val id: Int, face: Int, at: Pose, open: Boolean) {
    /** Card id, or -1 while the viewer may not know it. */
    var face by mutableIntStateOf(face)
    val x = Animatable(at.x)
    val y = Animatable(at.y)
    val turn = Animatable(at.turn)
    val size = Animatable(at.size)
    /** 0 = back, 1 = face. */
    val flip = Animatable(if (open) 1f else 0f)
    val lift = Animatable(0f)
    var z by mutableFloatStateOf(0f)
    var inHand by mutableStateOf(false)
    var best by mutableStateOf(false)

    suspend fun go(p: Pose, ms: Int, open: Boolean? = null, easing: Easing = FastOutSlowInEasing) = coroutineScope {
        launch { x.animateTo(p.x, tween(ms, easing = easing)) }
        launch { y.animateTo(p.y, tween(ms, easing = easing)) }
        launch { turn.animateTo(p.turn, tween(ms, easing = easing)) }
        launch { size.animateTo(p.size, tween(ms, easing = easing)) }
        if (lift.value != 0f) launch { lift.animateTo(0f, tween(ms / 2)) }
        if (open != null) launch { flip.animateTo(if (open) 1f else 0f, tween(ms * 3 / 4, ms / 8)) }
    }

    suspend fun put(p: Pose) {
        x.snapTo(p.x)
        y.snapTo(p.y)
        turn.snapTo(p.turn)
        size.snapTo(p.size)
        lift.snapTo(0f)
    }
}

/**
 * Moves the cards. It plays the events one after another and compares itself with the true position after that,
 * so a missed event can never leave a wrong card on the table.
 */
@Stable
class TableController(private val sound: (Snd) -> Unit = {}) {
    val nodes = mutableStateListOf<CardNode>()
    var geometry by mutableStateOf<TableGeometry?>(null)
    /** Nothing is moving: the player may act. */
    var idle by mutableStateOf(false)
        private set
    var stock by mutableIntStateOf(0)
        private set
    /** The hidden last card is still lying under the stock. */
    var lastHidden by mutableStateOf(false)
        private set
    var trump by mutableIntStateOf(0)
        private set
    var banner by mutableStateOf<Banner?>(null)
        private set
    val piles = mutableStateListOf(0, 0, 0, 0)
    /** How often the picture had to be corrected after a movement; only errors of this class make it grow. */
    var corrections = 0
        private set

    /** Something has been told that has not been shown yet. */
    val busy: Boolean get() = told != lastEvent
    internal var told = -1

    /** 1 = usual speed, more = slower. */
    var tempo = 1f
    /** Tests and people who dislike movement. */
    var instant = false

    private var hands: List<MutableList<CardNode>> = emptyList()
    private var table: List<MutableList<CardNode>> = emptyList()
    private var open: CardNode? = null
    private var nextId = 0
    private var key = Int.MIN_VALUE
    private var lastEvent = -1
    private var shown: TableView? = null
    private var shownGeometry: TableGeometry? = null

    private fun ms(t: Int) = (t * tempo).toInt()

    private suspend fun rest(t: Int) = delay((t * tempo).toLong())

    suspend fun follow(f: TableFeed) {
        val g = snapshotFlow { geometry }.first { it != null && it.n == f.view.n } ?: return
        if (f.key != key) lastEvent = -1
        val fresh = f.events.filter { it.id > lastEvent }
        val start = fresh.firstOrNull()?.ev?.type == Ev.DEAL
        val same = f.key == key && g == shownGeometry
        val gap = fresh.isNotEmpty() && fresh.first().id != lastEvent + 1
        if (!same && !(start && fresh.size == 1) || gap && !start || fresh.size > LATE || instant && fresh.isNotEmpty()) {
            snap(f)
            return
        }
        if (fresh.isEmpty()) {
            if (shown != f.view) check(f)
            idle = true
            return
        }
        idle = false
        key = f.key
        var i = 0
        while (i < fresh.size) {
            val e = fresh[i].ev
            if (e.type == Ev.DRAW || e.type == Ev.DRAW_OPEN) {
                // the cards of one trick are drawn quickly one after another
                val from = i
                while (i < fresh.size && (fresh[i].ev.type == Ev.DRAW || fresh[i].ev.type == Ev.DRAW_OPEN)) i++
                draw(g, fresh.subList(from, i).map { it.ev })
                lastEvent = fresh[i - 1].id
                continue
            }
            play(g, e)
            lastEvent = fresh[i].id
            i++
        }
        check(f)
        idle = true
    }

    /** Shows the position at once, without movement. */
    suspend fun snap(f: TableFeed) {
        val g = geometry ?: return
        val v = f.view
        key = f.key
        lastEvent = f.events.lastOrNull()?.id ?: lastEvent
        shown = v
        shownGeometry = g
        banner = null
        nodes.clear()
        hands = List(v.n) { ArrayList() }
        table = List(v.n) { ArrayList() }
        open = null
        trump = v.trump
        lastHidden = v.stockLeft > 0
        stock = (v.stockLeft - 2).coerceAtLeast(0)
        if (v.openCard >= 0) open = node(v.openCard, g.open, true, 1f)
        val mine = sorted(v.hand)
        for (p in 0 until v.n) for (k in 0 until v.counts[p]) {
            val c = if (p == 0) mine[k] else -1
            hands[p].add(node(c, g.hand(p, k, v.counts[p]), p == 0, 20f + k).also { it.inHand = p == 0 })
        }
        if (v.trickActive) for (p in 0 until v.n) {
            val faces = if (v.up[p]) Cards.list(v.played[p]) else IntArray(v.playedCount[p]) { -1 }
            for (k in faces.indices) table[p].add(node(faces[k], g.trick(p, k, faces.size), v.up[p], 40f + 10 * ((p - v.leader + v.n) % v.n) + k).also { it.best = p == v.best })
        }
        for (p in 0 until 4) piles[p] = if (p < v.n) v.piles[p] else 0
        idle = true
    }

    /** Compares what is shown with the truth. */
    private suspend fun check(f: TableFeed) {
        val v = f.view
        val hand = hands.firstOrNull()?.fold(0L) { a, n -> if (n.face >= 0) a or Cards.bit(n.face) else a } ?: 0L
        val counts = hands.map { it.size }
        val lying = if (v.trickActive) v.playedCount else List(v.n) { 0 }
        val left = stock + (if (open != null) 1 else 0) + (if (lastHidden) 1 else 0)
        if (hand != v.hand || counts != v.counts || table.map { it.size } != lying || left != v.stockLeft || (open?.face ?: -1) != v.openCard || trump != v.trump) {
            corrections++
            snap(f)
            return
        }
        for (p in 0 until v.n) piles[p] = v.piles[p]
        shown = v
    }

    private fun node(face: Int, at: Pose, open: Boolean, z: Float): CardNode {
        val n = CardNode(nextId++, face, at, open)
        n.z = z
        nodes.add(n)
        return n
    }

    private fun sorted(m: Long): List<Int> = Cards.list(m).sortedWith(compareBy({ if (Cards.suit(it) == trump) 1 else 0 }, { Cards.suit(it) }, { Cards.rank(it) }))

    /** Closes the gaps in a hand and puts my cards in order. */
    private fun CoroutineScope.arrange(g: TableGeometry, p: Int, time: Int = 260) {
        val h = hands[p]
        if (p == 0) {
            val order = sorted(h.fold(0L) { a, n -> if (n.face >= 0) a or Cards.bit(n.face) else a })
            h.sortBy { order.indexOf(it.face) }
        }
        h.forEachIndexed { k, n ->
            n.z = 20f + k
            launch { n.go(g.hand(p, k, h.size), ms(time)) }
        }
    }

    private suspend fun play(g: TableGeometry, e: Ev) {
        when (e.type) {
            Ev.DEAL -> deal(g, e)
            Ev.LEAD, Ev.UP, Ev.DOWN -> put(g, e)
            Ev.TAKE -> take(g, e.player)
            Ev.DRAW_LAST -> last(g, e)
            Ev.SWAP -> swap(g, e)
            Ev.BURA -> bura(g, e)
            Ev.REST -> sweep(g, e.player, hands[e.player])
        }
    }

    private suspend fun deal(g: TableGeometry, e: Ev) {
        nodes.clear()
        for (i in piles.indices) piles[i] = 0
        banner = null
        hands = List(g.n) { ArrayList() }
        table = List(g.n) { ArrayList() }
        open = null
        shownGeometry = g
        trump = Cards.suit(e.card)
        val mine = Cards.list(e.cards)
        val size = mine.size
        lastHidden = true
        stock = e.count - 1 + size * g.n
        rest(250)
        coroutineScope {
            for (k in 0 until size) for (p in 0 until g.n) {
                val n = node(if (p == 0) mine[k] else -1, g.stock, false, 60f + k * g.n + p)
                stock--
                hands[p].add(n)
                sound(Snd.DEAL)
                launch {
                    n.go(g.hand(p, k, size), ms(300), if (p == 0) true else null)
                    n.z = 20f + k
                }
                rest(if (g.n == 2) 85 else 65)
            }
        }
        // the open trump is laid under the stock
        val t = node(e.card, g.stock, false, 60f)
        stock--
        sound(Snd.PLACE)
        t.go(g.open.copy(size = g.open.size * 1.25f), ms(330), true)
        t.z = 1f
        t.go(g.open, ms(200))
        open = t
        coroutineScope { arrange(g, 0) }
        hands[0].forEach { it.inHand = true }
    }

    private suspend fun put(g: TableGeometry, e: Ev) {
        val p = e.player
        val faces = Cards.list(e.cards)
        val lead = e.type == Ev.LEAD
        if (lead) table.forEach { it.clear() }
        if (e.type != Ev.DOWN) for (t in table) for (n in t) n.best = false
        val from = if (p == 0) hands[0].filter { it.face in faces } else hands[p].takeLast(e.count)
        if (p != 0) from.forEachIndexed { k, n -> n.face = faces.getOrElse(k) { -1 } }
        hands[p].removeAll(from)
        val level = 40f + 10 * table.count { it.isNotEmpty() }
        table[p].addAll(from.sortedBy { it.face })
        coroutineScope {
            table[p].forEachIndexed { k, n ->
                n.inHand = false
                n.z = 60f + k
                launch {
                    rest(k * 60)
                    launch { rest(230); sound(Snd.PLACE) }
                    n.go(g.trick(p, k, e.count), ms(330), e.type != Ev.DOWN, LAND)
                    n.z = level + k
                }
            }
            arrange(g, p)
        }
        if (e.type != Ev.DOWN) for (n in table[p]) n.best = true
        if (p != 0) rest(140)
    }

    private suspend fun take(g: TableGeometry, p: Int) {
        rest(780)
        sweep(g, p, table.flatten())
        table.forEach { it.clear() }
        rest(90)
    }

    /** Cards go to the pile of a player. */
    private suspend fun sweep(g: TableGeometry, p: Int, cards: List<CardNode>) {
        if (cards.isEmpty()) return
        sound(Snd.TAKE)
        val moving = ArrayList(cards)
        coroutineScope {
            moving.forEachIndexed { k, n ->
                n.best = false
                n.inHand = false
                n.z = 70f + k
                launch {
                    rest(k * 28)
                    n.go(g.pile(p), ms(360), false)
                }
            }
        }
        nodes.removeAll(moving)
        hands.forEach { it.removeAll(moving) }
        piles[p] += moving.size
    }

    private suspend fun draw(g: TableGeometry, list: List<Ev>) = coroutineScope {
        val extra = IntArray(g.n)
        for (e in list) extra[e.player]++
        val total = IntArray(g.n) { hands[it].size + extra[it] }
        for (e in list) {
            val p = e.player
            val t = open
            val n = if (e.type == Ev.DRAW_OPEN && t != null) {
                open = null
                t
            } else {
                stock = (stock - 1).coerceAtLeast(0)
                node(e.card, g.stock, false, 60f)
            }
            n.z = 60f + hands[p].size
            hands[p].add(n)
            val k = hands[p].size - 1
            sound(Snd.DEAL)
            launch {
                n.go(g.hand(p, k, total[p]), ms(300), p == 0)
                // others may not see it any more
                if (p != 0 && e.type == Ev.DRAW) n.face = -1
                n.inHand = p == 0
            }
            rest(125)
        }
        rest(200)
        for (p in 0 until g.n) if (extra[p] > 0) arrange(g, p, 220)
    }

    /** The hidden last card is shown to everybody and changes the trump. */
    private suspend fun last(g: TableGeometry, e: Ev) {
        lastHidden = false
        val n = node(e.card, g.last, false, 80f)
        n.go(g.stage, ms(420), null)
        sound(Snd.TRUMP)
        n.flip.animateTo(1f, tween(ms(320)))
        trump = Cards.suit(e.card)
        banner = Banner.Trump(trump, e.player)
        rest(1500)
        banner = null
        hands[e.player].add(n)
        coroutineScope {
            launch { n.go(g.hand(e.player, hands[e.player].size - 1, hands[e.player].size), ms(380), e.player == 0) }
            rest(120)
        }
        n.inHand = e.player == 0
        coroutineScope { arrange(g, e.player) }
    }

    private suspend fun swap(g: TableGeometry, e: Ev) {
        val ace = open ?: return
        val six = Cards.card(Cards.suit(ace.face), Cards.SIX)
        val h = hands[e.player]
        val n = (if (e.player == 0) h.firstOrNull { it.face == six } else h.lastOrNull()) ?: return
        n.face = six
        n.inHand = false
        banner = Banner.Swap(e.player)
        sound(Snd.PLACE)
        n.z = 61f
        ace.z = 62f
        coroutineScope {
            launch { n.go(g.stage.copy(x = g.stage.x - g.width * 0.55f, size = 1f), ms(330), true) }
            launch { ace.go(g.stage.copy(x = g.stage.x + g.width * 0.55f, size = 1f), ms(330), true) }
        }
        rest(550)
        h.remove(n)
        h.add(ace)
        open = n
        sound(Snd.DEAL)
        coroutineScope {
            launch { n.go(g.open, ms(330), true); n.z = 1f }
            launch { ace.go(g.hand(e.player, h.size - 1, h.size), ms(330), e.player == 0) }
        }
        ace.inHand = e.player == 0
        banner = null
        coroutineScope { arrange(g, e.player) }
    }

    private suspend fun bura(g: TableGeometry, e: Ev) {
        val p = e.player
        banner = Banner.Bura(p)
        sound(Snd.TRUMP)
        val faces = Cards.list(e.cards)
        hands[p].forEachIndexed { k, n -> if (p != 0) n.face = faces.getOrElse(k) { -1 } }
        coroutineScope {
            hands[p].forEachIndexed { k, n ->
                n.inHand = false
                n.z = 70f + k
                launch { n.go(g.fan(k, hands[p].size), ms(420), true) }
            }
        }
        rest(1500)
        banner = null
        stock = 0
        lastHidden = false
        val all = nodes.toList()
        open = null
        sweep(g, p, all)
    }

    suspend fun select(mask: Long) = coroutineScope {
        for (n in hands.firstOrNull().orEmpty()) {
            val up = if (n.inHand && n.face >= 0 && Cards.has(mask, n.face)) 1f else 0f
            if (n.lift.targetValue != up) launch { n.lift.animateTo(up, spring(0.62f, Spring.StiffnessMediumLow)) }
        }
    }

    private companion object {
        /** More events than this are not played but skipped. */
        const val LATE = 26

        /** Falls on the table a little too far and comes back. */
        val LAND = CubicBezierEasing(0.25f, 0.9f, 0.35f, 1.06f)
    }
}

/** Where everything lies on a table of w x h dp. */
data class TableGeometry(val w: Float, val h: Float, val n: Int) {
    /** Width of a card in my hand. */
    val width: Float = minOf(((w - 30) / 4.6f), h * 0.155f).coerceIn(48f, 88f)
    val height: Float = width * RATIO
    private val small = if (n == 2) 0.56f else 0.44f
    private val oppY = 14f + height * small / 2
    val handY = h - height / 2 - 10f
    private val top = oppY + height * small / 2 + (if (n == 2) 6f else 26f)
    private val bottom = handY - height / 2 - 26f
    private val middle = (top + bottom) / 2
    private val room = bottom - top
    private val trickSize = if (n == 2) minOf(0.84f, room / 2.1f / height) else minOf(0.78f, room / 2.35f / height)
    private val stockSize = minOf(0.72f, trickSize)
    private val left = 14f + height * stockSize * 0.62f

    val stock = Pose(left - width * stockSize * 0.12f, if (n == 2) middle else bottom - height * stockSize / 2 - minOf(26f, room * 0.06f), 0f, stockSize)
    /** The open trump looks out from under the stock. */
    val open = Pose(stock.x + width * stockSize * 0.52f, stock.y, 90f, stockSize)
    val last = Pose(stock.x, stock.y, 0f, stockSize)
    val stage = Pose(w / 2, middle, 0f, 1.5f)
    private val trickX = if (n == 2) (stock.x + width * stockSize * 1.4f + w) / 2 else w / 2 + width * 0.25f

    fun hand(p: Int, k: Int, count: Int): Pose {
        if (p == 0) {
            val step = if (count <= 1) 0f else minOf(width * 0.94f, (w - 30 - width) / (count - 1))
            val off = k - (count - 1) / 2f
            return Pose(w / 2 + off * step, handY + off * off * 1.6f, off * 2.6f, 1f)
        }
        val c = seat(p)
        val off = k - (count - 1) / 2f
        return Pose(c.first + off * width * small * 0.34f, c.second - off * off * 0.7f, -off * 5f, small)
    }

    /** Centre of the cards of another player. */
    fun seat(p: Int): Pair<Float, Float> = when (n) {
        2 -> w / 2 to oppY
        3 -> (if (p == 1) w * 0.24f else w * 0.76f) to oppY
        else -> (when (p) { 1 -> w * 0.17f; 2 -> w * 0.5f; else -> w * 0.83f }) to oppY
    }

    fun trick(p: Int, k: Int, count: Int): Pose {
        val step = if (count <= 1) 0f else minOf(width * trickSize * (if (n == 2) 0.62f else 0.42f), (w * (if (n == 2) 0.66f else 0.42f) - width * trickSize) / (count - 1))
        val off = (k - (count - 1) / 2f) * step
        val ch = height * trickSize
        val (x, y) = when {
            n == 2 -> trickX to (if (p == 0) middle + ch * 0.52f else middle - ch * 0.52f)
            p == 0 -> trickX to bottom - ch / 2
            n == 3 -> (if (p == 1) w * 0.27f else w * 0.73f) to top + ch / 2 + minOf(18f, room * 0.05f)
            p == 2 -> w * 0.5f to top + ch * 0.42f
            else -> (if (p == 1) w * 0.2f else w * 0.8f) to top + ch * 0.62f
        }
        return Pose(x + off, y, (if (p == 0) -1.5f else 1.5f) + (k - (count - 1) / 2f) * 2f, trickSize)
    }

    fun pile(p: Int): Pose = when {
        p == 0 -> Pose(w - 14f - width * PILE / 2, bottom + 8f - height * PILE / 2, 0f, PILE)
        n == 2 -> Pose(w - 14f - width * PILE / 2, oppY, 0f, PILE)
        else -> seat(p).let { Pose(it.first, it.second, 0f, small * 0.7f) }
    }

    fun fan(k: Int, count: Int): Pose {
        val step = minOf(width * 0.8f, (w - 40 - width) / (count - 1).coerceAtLeast(1))
        val off = k - (count - 1) / 2f
        return Pose(w / 2 + off * step, middle + off * off * 3f, off * 5f, 1f)
    }

    companion object {
        const val RATIO = 1.46f
        const val PILE = 0.42f
    }
}
