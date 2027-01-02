package uz.burkozel.pro.ui.board

import androidx.compose.animation.core.tween
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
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
import uz.burkozel.games.Board
import uz.burkozel.games.Flow
import uz.burkozel.games.Kind
import uz.burkozel.games.Pack
import uz.burkozel.games.Place
import uz.burkozel.games.Say
import uz.burkozel.games.Shift
import uz.burkozel.games.Spot
import uz.burkozel.online.NumberedEv
import uz.burkozel.pro.ui.table.CardNode
import uz.burkozel.pro.ui.table.Pose
import uz.burkozel.pro.ui.table.Snd

/** What the table is told: the present position and the numbered movements that have led to it. */
data class BoardFeed(val key: Int, val board: Board, val events: List<NumberedEv>)

/** A word said at the table. */
data class Word(val note: Int, val seat: Int, val arg: Int)

/**
 * Moves the cards of the common games. My hand, the table and the open card are real cards; the hands of the others, the stock
 * and the piles are only numbers. After every movement the picture is compared with the true position.
 */
@Stable
class BoardController(private val sound: (Snd) -> Unit = {}) {
    val nodes = mutableStateListOf<CardNode>()
    var plan by mutableStateOf<Plan?>(null)
    var idle by mutableStateOf(false)
        private set
    val counts = mutableStateListOf(0, 0, 0, 0)
    val piles = mutableStateListOf(0, 0, 0, 0)
    var stock by mutableIntStateOf(0)
        private set
    var heap by mutableIntStateOf(0)
        private set
    var sign by mutableIntStateOf(-1)
        private set
    var word by mutableStateOf<Word?>(null)
        private set
    var corrections = 0
        private set
    var tempo = 1f

    /** Nothing moves: for still pictures and tests. */
    var instant = false
    val busy: Boolean get() = told != lastEvent
    internal var told = -1

    private val hand = ArrayList<CardNode>()
    private val lying = ArrayList<Pair<CardNode, Spot>>()
    private var open: CardNode? = null
    private var nextId = 0
    private var key = Int.MIN_VALUE
    private var lastEvent = -1
    private var shown: Board? = null
    private var shownPlan: Plan? = null
    private var kind = Kind.DURAK

    private fun ms(t: Int) = (t * tempo).toInt()
    private suspend fun rest(t: Int) = delay((t * tempo).toLong())

    suspend fun follow(f: BoardFeed) {
        val g = snapshotFlow { plan }.first { it != null && it.n == f.board.n && it.kind == f.board.kind } ?: return
        kind = f.board.kind
        if (f.key != key) lastEvent = -1
        val fresh = f.events.filter { it.id > lastEvent }
        val start = (fresh.firstOrNull()?.act as? Flow)?.note == Say.DEAL
        val same = f.key == key && g == shownPlan
        val gap = fresh.isNotEmpty() && fresh.first().id != lastEvent + 1
        if (instant || !same && !(start && fresh.size < 4) || gap && !start || fresh.size > LATE) {
            snap(f)
            return
        }
        if (fresh.isEmpty()) {
            if (shown != f.board) check(f)
            idle = true
            return
        }
        idle = false
        key = f.key
        for (e in fresh) {
            play(g, e.act as? Flow ?: continue)
            lastEvent = e.id
        }
        check(f)
        idle = true
    }

    /** Shows the position at once. */
    suspend fun snap(f: BoardFeed) {
        val g = plan ?: return
        val b = f.board
        key = f.key
        lastEvent = f.events.lastOrNull()?.id ?: lastEvent
        shown = b
        shownPlan = g
        kind = b.kind
        word = null
        nodes.clear()
        hand.clear()
        lying.clear()
        open = null
        numbers(b)
        val count = Pack.count(b.hand)
        for ((k, c) in sorted(b.hand).withIndex()) hand.add(node(c, g.hand(k, count), true, HAND + k).also { it.inHand = true })
        val slots = slots(b.table)
        for (s in b.table) lying.add(node(s.card, g.table(s.slot, s.layer, slots, count), s.card >= 0, level(s)) to s)
        if (b.open >= 0) open = node(b.open, g.open(count), true, 1f)
        idle = true
    }

    private fun numbers(b: Board) {
        for (p in 0 until 4) {
            counts[p] = b.counts.getOrElse(p) { 0 }
            piles[p] = b.piles.getOrElse(p) { 0 }
        }
        stock = b.stock
        heap = b.heap
        sign = b.sign
    }

    private suspend fun check(f: BoardFeed) {
        val b = f.board
        val mine = hand.fold(0L) { a, n -> if (n.face >= 0) a or Pack.bit(n.face) else a }
        fun simple(l: List<Spot>) = if (kind == Kind.ISHON) l.size else l.map { if (kind == Kind.O108) it.card else it.card * 100 + it.slot }.sorted()
        val table = lying.map { it.second }
        val right = mine == b.hand && counts.take(b.n) == b.counts && simple(table) == simple(b.table) && (open?.face ?: -1) == b.open && piles.take(b.n) == b.piles &&
            (kind == Kind.O108 || stock == b.stock)
        if (!right) {
            corrections++
            snap(f)
            return
        }
        numbers(b)
        shown = b
    }

    private fun slots(l: List<Spot>) = (l.maxOfOrNull { it.slot } ?: -1) + 1
    private fun level(s: Spot) = TABLE + when (kind) {
        Kind.NINE -> 8f - s.slot % 9 + s.slot / 9 * 9
        Kind.DURAK, Kind.PIRRA -> s.slot + s.layer * 20f
        else -> s.layer + s.slot * 50f
    }

    private fun node(face: Int, at: Pose, open: Boolean, z: Float): CardNode {
        val n = CardNode(nextId++, face, at, open)
        n.z = z
        nodes.add(n)
        return n
    }

    private fun sorted(m: Long): List<Int> = Pack.list(m).sortedWith(
        // where the value matters cards of one value stand together, elsewhere the suits
        if (kind == Kind.ISHON || kind == Kind.PIRRA) compareBy({ Pack.value(it) }, { Pack.suit(it) })
        else compareBy({ if (kind == Kind.DURAK && Pack.suit(it) == sign) 1 else 0 }, { Pack.suit(it) }, { Pack.value(it) }),
    )

    private fun CoroutineScope.arrange(g: Plan, time: Int = 240) {
        val order = sorted(hand.fold(0L) { a, n -> if (n.face >= 0) a or Pack.bit(n.face) else a })
        hand.sortBy { order.indexOf(it.face) }
        val count = hand.size
        hand.forEachIndexed { k, n ->
            n.z = HAND + k
            go(n, g.hand(k, count), time)
        }
        val s = slots(lying.map { it.second })
        for ((n, at) in lying) go(n, g.table(at.slot, at.layer, s, count), time)
        open?.let { go(it, g.open(count), time) }
    }

    private fun CoroutineScope.go(n: CardNode, p: Pose, time: Int) {
        if (n.x.targetValue != p.x || n.y.targetValue != p.y || n.turn.targetValue != p.turn || n.size.targetValue != p.size) launch { n.go(p, ms(time)) }
    }

    private suspend fun play(g: Plan, f: Flow) {
        if (f.note == Say.DEAL) {
            nodes.clear()
            hand.clear()
            lying.clear()
            open = null
            for (p in 0 until 4) {
                counts[p] = 0
                piles[p] = 0
            }
            heap = 0
            stock = f.arg
            shownPlan = g
            // the trump is only known when the open card has come
            sign = f.shifts.firstOrNull { it.to == Place.OPEN }?.let { Pack.suit(it.card) } ?: -1
            rest(200)
        }
        val leaving = f.shifts.any { it.from == Place.TABLE && it.to != Place.TABLE }
        if (leaving && f.note == Say.NOTHING) rest(520)
        if (f.note == Say.SHUFFLE) {
            stock = f.arg
            while (lying.size > 1) nodes.remove(lying.removeAt(0).first)
        }
        if (f.note == Say.SUIT) sign = f.arg
        val said = f.note != Say.NOTHING && f.note != Say.DEAL && f.note != Say.SHUFFLE
        if (said) {
            word = Word(f.note, f.seat, f.arg)
            if (f.note == Say.LIAR || f.note == Say.HONEST || f.note == Say.CLEAN || f.note == Say.FOUR) sound(Snd.TRUMP)
            rest(if (f.shifts.isEmpty() || leaving) 820 else 260)
        }
        if (f.shifts.isNotEmpty()) shifts(g, f.shifts, f.note == Say.DEAL)
        if (f.shifts.any { it.from == Place.TABLE && it.to == Place.TABLE }) rest(1300)
        if (said) {
            rest(if (f.shifts.isEmpty()) 60 else 380)
            word = null
        }
    }

    private suspend fun shifts(g: Plan, list: List<Shift>, dealing: Boolean) {
        val gap = when { dealing -> if (list.size > 30) 32 else 60; list.size > 8 -> 28; else -> 70 }
        val going = HashSet<CardNode>()
        // where my hand will end up
        val count = hand.size + list.count { it.to == Place.HAND } - list.count { it.from == Place.HAND }
        val end = ArrayList(lying.map { it.second })
        for (s in list) if (s.to == Place.TABLE) end.add(Spot(s.card, s.slot, s.layer))
        val slots = slots(end)
        sound(if (list[0].to == Place.TABLE) Snd.PLACE else if (list[0].from == Place.TABLE) Snd.TAKE else Snd.DEAL)
        coroutineScope {
            for ((i, s) in list.withIndex()) {
                val n = leave(g, s)
                going.add(n)
                n.inHand = false
                n.best = false
                n.z = FLY + i
                // an opened card of Ishonmayman stays face down when it has reached the table
                val closed = kind == Kind.ISHON && s.to == Place.TABLE && s.slot == 0
                if (s.card >= 0) n.face = s.card
                when {
                    s.to == Place.TABLE -> lying.add(n to Spot(if (closed) -1 else s.card, s.slot, s.layer))
                    s.to == Place.HAND -> hand.add(n)
                    s.to == Place.OPEN -> open = n
                }
                launch {
                    val to = when (s.to) {
                        Place.TABLE -> g.table(s.slot, s.layer, slots, count)
                        Place.HAND -> g.hand((hand.size - 1).coerceAtLeast(0), maxOf(count, hand.size))
                        Place.OPEN -> g.open(count)
                        Place.HEAP -> g.heap(count)
                        Place.STOCK -> g.stock(count)
                        in 1..3 -> g.from(s.to)
                        else -> g.pile(s.to - Place.PILE, count)
                    }
                    val face = s.card >= 0 && !closed && (s.to == Place.TABLE || s.to == Place.HAND || s.to == Place.OPEN)
                    n.go(to, ms(if (dealing) 260 else 320), face)
                    when {
                        s.to == Place.TABLE -> {
                            n.z = level(Spot(s.card, s.slot, s.layer))
                            if (closed) n.face = -1
                        }
                        s.to == Place.HAND -> n.inHand = true
                        s.to == Place.OPEN -> n.z = 1f
                        else -> nodes.remove(n)
                    }
                    when (s.to) {
                        in 0..3 -> counts[s.to]++
                        in 4..7 -> piles[s.to - 4]++
                        Place.HEAP -> heap++
                    }
                }
                if (dealing && i % 3 == 0) sound(Snd.DEAL)
                delay(ms(gap).toLong())
            }
        }
        // only the two upper cards of 108 are kept
        if (kind == Kind.O108) while (lying.size > 2) nodes.remove(lying.removeAt(0).first)
        coroutineScope { arrange(g) }
    }

    /** Takes the card from its place, or makes it when it has only been a number there. */
    private fun leave(g: Plan, s: Shift): CardNode {
        val count = hand.size
        when (s.from) {
            Place.HAND -> {
                counts[0]--
                hand.firstOrNull { it.face == s.card }?.let {
                    hand.remove(it)
                    return it
                }
                return node(s.card, g.from(0), true, FLY)
            }
            in 1..3 -> {
                counts[s.from]--
                return node(s.card, g.from(s.from), false, FLY)
            }
            Place.TABLE -> {
                val at = lying.indexOfFirst { s.card >= 0 && it.second.card == s.card }.let { if (it >= 0) it else lying.indexOfFirst { x -> x.second.card < 0 } }
                if (at >= 0) return lying.removeAt(at).first
                return node(s.card, g.table(s.slot, s.layer, s.slot + 1, count), s.card >= 0, FLY)
            }
            Place.OPEN -> open?.let {
                open = null
                return it
            }
            else -> stock = (stock - 1).coerceAtLeast(0)
        }
        return node(s.card, g.stock(count), false, FLY)
    }

    suspend fun select(mask: Long) = coroutineScope {
        for (n in hand) {
            val up = if (n.inHand && n.face >= 0 && Pack.has(mask, n.face)) 1f else 0f
            if (n.lift.targetValue != up) launch { n.lift.animateTo(up, tween(130)) }
        }
        for ((n, s) in lying) n.best = s.card >= 0 && Pack.has(mask, s.card)
    }

    companion object {
        private const val LATE = 14
        private const val TABLE = 100f
        private const val HAND = 300f
        private const val FLY = 400f
    }
}
