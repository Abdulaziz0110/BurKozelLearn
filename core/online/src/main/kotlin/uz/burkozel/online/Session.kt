package uz.burkozel.online

import uz.burkozel.engine.Move
import uz.burkozel.engine.TableView
import uz.burkozel.games.Act
import uz.burkozel.games.Board
import uz.burkozel.games.Deal
import uz.burkozel.games.Kind
import uz.burkozel.games.Look
import uz.burkozel.games.Rules
import uz.burkozel.online.Wire.bytes
import uz.burkozel.online.Wire.move
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException
import java.security.GeneralSecurityException
import java.util.concurrent.ThreadLocalRandom
import javax.crypto.spec.SecretKeySpec

enum class Stage {
    /** The host waits for his friends. */
    WAITING,
    /** The guest looks for the host. */
    JOINING,
    /** The guest has a seat and waits for the others. */
    LOBBY,
    /** Everybody is here, the cards are being shuffled. */
    SHUFFLING,
    PLAYING,
    ROUND_END,
    GAME_END,
    /** The friend (or the host) has left the game. */
    LEFT,
    /** There is no free seat behind this code. */
    BUSY,
    /** The friend has a different version of the application. */
    VERSION,
}

/** Somebody at the table. */
data class Player(
    val name: String,
    val kind: Kind = Kind.HUMAN,
    val away: Boolean = false,
    val online: Boolean = true,
    /** Has pressed "next" at the end of a round. */
    val ready: Boolean = false,
    /** Number and index of his last quick word. */
    val reactId: Int = 0,
    val react: Int = 0,
) {
    enum class Kind { EMPTY, HUMAN, BOT }

    val bot: Boolean get() = kind == Kind.BOT
    val empty: Boolean get() = kind == Kind.EMPTY
}

/** End of a round by sides; index 0 is always mine. fair = the deck has been checked, null while it can not be. */
data class RoundResult(val points: List<Int>, val penalties: List<Int>, val bura: Int, val kozel: Int, val fair: Boolean?)

/** Everything the screen has to show. Seats are turned: index 0 is always "me"; sides as well. */
data class OnlineState(
    val stage: Stage,
    val code: String,
    val host: Boolean,
    val players: List<Player> = emptyList(),
    val rules: Rules = Rules(Kind.BURKOZEL, 2),
    val look: Look? = null,
    val game: Int = 1,
    val round: Int = 0,
    val events: List<NumberedEv> = emptyList(),
    val totals: List<Int> = listOf(0, 0),
    /** How many games each side has lost. */
    val goats: List<Int> = listOf(0, 0),
    val result: RoundResult? = null,
    /** My move is on its way to the host. */
    val sending: Boolean = false,
    /** Name of the one who has left, for [Stage.LEFT]. */
    val gone: String = "",
    /** Where the host sits, seen from here. */
    val hostSeat: Int = 0,
) {
    val teams: Boolean get() = rules.teams

    /** The table of Burkozel, null in the other games. */
    val view: TableView? get() = look as? TableView

    /** The table of the other games. */
    val board: Board? get() = look as? Board

    val meReady: Boolean get() = players.firstOrNull()?.ready == true

    /** The other one at a table for two; null while nobody is there. */
    val friend: Player? get() = players.getOrNull(1)?.takeIf { !it.empty }

    /** Players who are people and not me. */
    val friends: List<Player> get() = players.drop(1).filter { it.kind == Player.Kind.HUMAN }
}

/** A bot has to think: whoever drives the session does it away from the lock and hands the move back. */
class BotTask internal constructor(internal val key: Int, internal val index: Int, val deal: Deal)

/**
 * One side of an online game. All methods may be called from any thread. The session neither sleeps nor touches the network:
 * whoever drives it asks [outgoing] for the next messages and hands over the received ones.
 */
abstract class Session internal constructor(val room: Room, name: String, private val changed: (OnlineState) -> Unit) {
    protected val name = Wire.cleanName(name)
    protected var now = 0L
    protected var absent = false
    protected var left = false
    protected var otherVersion = false
    protected var reactOut = 0
    protected var reactOutId = 0
    private var last: OnlineState? = null

    abstract val host: Boolean

    /** Called when there is something to send right now. */
    var onDirty: () -> Unit = {}

    protected abstract fun build(): OnlineState
    protected abstract fun hear(plain: ByteArray)

    /** Has to say everything again as soon as possible. */
    protected abstract fun urge()
    protected abstract fun letters(): List<ByteArray>
    protected open fun clock() = Unit

    /** What has to be stored to continue after the application has been closed; null when there is nothing to continue. */
    abstract fun save(): ByteArray?

    abstract fun play(m: Move)
    abstract fun ready()

    /** A bot that has to move now, null most of the time. Only the host has bots. */
    open fun botTask(time: Long): BotTask? = null
    open fun botMove(t: BotTask, m: Move) = Unit

    @get:Synchronized
    val state: OnlineState get() = last ?: build().also { last = it }

    protected fun update(urgent: Boolean = true) {
        val s = build()
        if (urgent) urge()
        if (s != last) {
            last = s
            changed(s)
        }
        if (urgent) onDirty()
    }

    @Synchronized
    fun receive(sealed: ByteArray, time: Long) {
        now = maxOf(now, time)
        if (left) return
        val plain = room.open(sealed, toHost = host) ?: return
        try {
            hear(plain)
        } catch (e: OldVersion) {
            otherVersion = true
            update(false)
        } catch (e: IOException) {
            // damaged message: the next one will repeat everything
        } catch (e: IllegalArgumentException) {
            // the same
        }
    }

    /** Lets the clock run while there is no connection: a friend may have gone silent. */
    @Synchronized
    fun tick(time: Long) {
        now = maxOf(now, time)
        clock()
        update(false)
    }

    /** A connection has appeared: say everything again at once. */
    @Synchronized
    fun connected() = urge()

    /** Messages that have to go out now. */
    @Synchronized
    fun outgoing(time: Long): List<ByteArray> {
        tick(time)
        return if (left) emptyList() else letters()
    }

    @Synchronized
    open fun react(i: Int) {
        reactOut = i
        reactOutId++
        update()
    }

    @Synchronized
    fun setAway(value: Boolean) {
        if (absent == value) return
        absent = value
        update()
    }

    /** Leaves for good; returns the farewell messages. */
    @Synchronized
    fun leave(): List<ByteArray> {
        if (left) return emptyList()
        left = true
        urge()
        return letters()
    }

    companion object {
        internal const val NEVER = Long.MIN_VALUE
        const val REPEAT_MS = 1200L
        const val BEAT_MS = 4000L
        /** Without a word for this long a friend is shown as disconnected. */
        const val SILENT_MS = 11_000L
        /** At a table for three or four a bot plays for the one who has been silent this long. */
        const val REPLACE_MS = 40_000L
        /** At such a table nobody can hold up the others longer than this after a round. */
        const val WAIT_READY_MS = 25_000L
        const val BOT_MS = 1100L
        const val BOT_AFTER_TRICK_MS = 1900L
        const val REACTIONS = 8
        private const val KEEP_EVENTS = 40

        internal fun newId(): Long = ThreadLocalRandom.current().nextLong(1, Long.MAX_VALUE)
        internal fun trim(l: ArrayList<NumberedEv>) {
            while (l.size > KEEP_EVENTS) l.removeAt(0)
        }

        /** Continues a stored session. Null when the data can not be read. */
        fun restore(data: ByteArray, name: String, changed: (OnlineState) -> Unit): Session? = try {
            val i = DataInputStream(ByteArrayInputStream(data))
            when (i.readUnsignedByte()) {
                HostSession.MARK -> HostSession.read(i, name, changed)
                GuestSession.MARK -> GuestSession.read(i, name, changed)
                else -> null
            }
        } catch (e: IOException) {
            null
        } catch (e: IllegalStateException) {
            null
        } catch (e: IllegalArgumentException) {
            null
        } catch (e: GeneralSecurityException) {
            null
        }
    }
}

/** One seat at the table of the host. */
private class Place {
    var kind = Player.Kind.EMPTY
    /** Id of the guest; a bot that plays for a silent guest keeps it, so he can come back. */
    var id = 0L
    var pub = ByteArray(0)
    var key: SecretKeySpec? = null
    /** He has used the common key at least once. */
    var sealed = false
    var name = ""
    var away = false
    var heard = Session.NEVER
    var sentAt = Session.NEVER
    var dirty = true
    /** Number of the last state he has confirmed. */
    var state = 0
    var ackMove = 0
    var seed = ByteArray(0)
    var ready = false
    var reactId = 0
    var react = 0
    val events = ArrayList<NumberedEv>()

    val human get() = kind == Player.Kind.HUMAN

    fun clear() {
        kind = Player.Kind.EMPTY
        id = 0L
        pub = ByteArray(0)
        key = null
        sealed = false
        name = ""
        away = false
        heard = Session.NEVER
        sentAt = Session.NEVER
        dirty = true
        state = 0
        ackMove = 0
        seed = ByteArray(0)
        ready = false
        reactId = 0
        react = 0
    }
}

/**
 * The phone that keeps the cards and watches over the rules. The host sits at seat 0, the guests at the next ones;
 * empty seats can be given to bots. With [teams] the opposite seats play together.
 */
class HostSession(room: Room, name: String, private val rules: Rules, changed: (OnlineState) -> Unit) : Session(room, name, changed) {
    constructor(room: Room, name: String, size: Int = 2, teams: Boolean = false, changed: (OnlineState) -> Unit) :
        this(room, name, Rules(Kind.BURKOZEL, size.coerceIn(2, 4), teams && size == 4), changed)

    override val host get() = true
    private val n = rules.n
    private val teams = rules.teams
    private val sides = rules.sides
    private var keys = PairKeys.new()
    private var hostId = newId()
    private val places = MutableList(n) { Place() }
    /** Strangers who have to hear that the table is full. */
    private val refused = LinkedHashMap<Long, ByteArray>()
    private var stateId = 1
    private var game = 1
    private var roundNo = 1
    private var phase = Phase.LOBBY
    private var hostSeed = FairDeck.newSeed()
    private var round: Deal? = null
    private val moves = ArrayList<Move>()
    private var firstEvent = 0
    private var nextEvent = 0
    private val totals = IntArray(4)
    private val goats = IntArray(4)
    private var gone: String? = null
    private var endedAt = NEVER
    private var botAt = NEVER
    private var botIndex = -1
    private var botSince = NEVER

    init {
        places[0].kind = Player.Kind.HUMAN
        places[0].name = this.name
    }

    /** The first move goes round, exactly as in the game with bots. */
    private fun firstLeader() = (game + roundNo) % n

    private fun side(seat: Int) = if (teams) seat % 2 else seat

    /** Sides as the given seat counts them: his own first. */
    private fun turned(a: IntArray, seat: Int): List<Int> = List(sides) { a[if (teams) (seat + it) % 2 else (seat + it) % n] }

    private fun heardLately(p: Place) = p.heard != NEVER && now - p.heard < SILENT_MS

    private fun people(seat: Int): List<Player> = List(n) {
        val k = (seat + it) % n
        val p = places[k]
        if (k == 0) Player(name, Player.Kind.HUMAN, absent, true, p.ready, reactOutId, reactOut)
        else Player(p.name, p.kind, p.away && p.human, !p.human || heardLately(p), p.ready, p.reactId, p.react)
    }

    private fun kozel(): Int = if (phase != Phase.GAME_END) -1 else rules.loser(totals)

    override fun build(): OnlineState {
        val r = round
        val k = kozel()
        return OnlineState(
            stage = when {
                gone != null -> Stage.LEFT
                otherVersion -> Stage.VERSION
                phase == Phase.LOBBY -> Stage.WAITING
                phase == Phase.SEED -> Stage.SHUFFLING
                phase == Phase.PLAY -> Stage.PLAYING
                phase == Phase.ROUND_END -> Stage.ROUND_END
                else -> Stage.GAME_END
            },
            code = room.code, host = true, players = people(0), rules = rules,
            look = r?.look(0), game = game, round = roundNo, events = ArrayList(places[0].events),
            totals = turned(totals, 0), goats = turned(goats, 0),
            result = if (r != null && r.over && (phase == Phase.ROUND_END || phase == Phase.GAME_END)) RoundResult(
                List(sides) { r.points(it) }, List(sides) { r.gain(it) }, r.bura, k, null
            ) else null,
            gone = gone ?: "",
        )
    }

    override fun urge() {
        for (p in places) p.dirty = true
    }

    private fun step() {
        stateId++
        update()
    }

    // ------------------------------------------------------------------ people
    override fun hear(plain: ByteArray) {
        val e = Wire.open(plain)
        if (e.guestId == 0L) return
        var seat = places.indexOfFirst { it.id == e.guestId }
        val known = if (seat > 0) places[seat] else null
        // everybody at the table knows the code and hears the numbers of the others: only the first key of a guest counts
        if (known != null && !known.pub.contentEquals(e.pub)) return
        val key = (if (known != null) known.key else keys.with(e.pub)) ?: return
        val m = Wire.readGuest(if (e.secret) Aes.open(key, e.body, toHost = true) ?: return else e.body)
        // and an open message in the name of somebody who already closes his is a forgery
        if (known != null && known.sealed && !e.secret) return
        otherVersion = false
        var fresh = false
        if (seat < 0) {
            if (m.left || gone != null) return
            seat = freeSeat()
            if (seat < 0) {
                if (refused.size < 8) refused[e.guestId] = e.pub
                onDirty()
                return
            }
            val p = places[seat]
            p.clear()
            p.kind = Player.Kind.HUMAN
            p.id = e.guestId
            p.name = m.name
            p.pub = e.pub
            p.key = key
            fresh = true
        }
        val p = places[seat]
        if (e.secret) p.sealed = true
        p.heard = now
        if (m.left) {
            goodbye(seat)
            return
        }
        // the one a bot has been playing for is back
        if (p.kind == Player.Kind.BOT) {
            p.kind = Player.Kind.HUMAN
            fresh = true
        }
        var news = fresh || m.name != p.name || m.away != p.away
        p.name = m.name
        p.away = m.away
        if (m.lastState in (p.state + 1)..stateId) p.state = m.lastState
        if (m.reactId > p.reactId) {
            p.reactId = m.reactId
            p.react = m.react.coerceIn(0, REACTIONS - 1)
            news = true
        }
        if (phase == Phase.LOBBY) {
            // two against two: the host first chooses his partner
            if (!teams && places.drop(1).all { it.human && heardLately(it) }) begin() else if (news) step() else update(false)
            return
        }
        if (phase == Phase.SEED && m.seedGame == game && m.seedRound == roundNo && m.seed.size == FairDeck.SEED && p.seed.isEmpty()) {
            p.seed = m.seed
            if (!deal()) step()
            return
        }
        val w = m.move
        if (w != null && w.id > p.ackMove) {
            p.ackMove = w.id
            val r = round
            // a move for another moment (or one against the rules) is only confirmed: the guest then sees the true table
            if (phase == Phase.PLAY && r != null && w.game == game && w.round == roundNo && w.index == moves.size && r.turn == seat && r.legal(w.move)) make(w.move)
            step()
            return
        }
        if (m.readyKey == Wire.key(game, roundNo) && !p.ready && (phase == Phase.ROUND_END || phase == Phase.GAME_END)) {
            p.ready = true
            if (!goOn()) step()
            return
        }
        // the others have to hear it too
        if (fresh || news && n > 2) step() else update(false)
        if (p.state != stateId && (p.sentAt == NEVER || now - p.sentAt > REPEAT_MS / 2)) {
            p.dirty = true
            onDirty()
        }
    }

    /** An empty seat, then a bot nobody is going to come back to, then the seat of somebody who has disappeared. */
    private fun freeSeat(): Int {
        for (i in 1 until n) if (places[i].kind == Player.Kind.EMPTY) return i
        for (i in 1 until n) if (places[i].kind == Player.Kind.BOT && places[i].id == 0L) return i
        for (i in 1 until n) if (places[i].id != 0L && !heardLately(places[i])) return i
        return -1
    }

    private fun goodbye(seat: Int) {
        val p = places[seat]
        val who = p.name
        when {
            phase == Phase.LOBBY -> {
                p.clear()
                step()
            }
            n == 2 || (1 until n).none { it != seat && places[it].human } -> {
                gone = who
                update()
            }
            else -> {
                replace(seat, false)
                step()
            }
        }
    }

    /** A bot plays on for the guest. */
    private fun replace(seat: Int, mayReturn: Boolean) {
        val p = places[seat]
        p.kind = Player.Kind.BOT
        p.ready = false
        p.away = false
        if (!mayReturn) {
            p.id = 0L
            p.pub = ByteArray(0)
            p.key = null
            p.name = botName()
        }
        botAt = now + BOT_MS
        botIndex = -1
        if (phase == Phase.SEED) deal() else goOn()
    }

    /** The game begins; the empty seats get bots. Needs at least one friend. */
    @Synchronized
    fun begin() {
        if (phase != Phase.LOBBY || places.drop(1).none { it.human && heardLately(it) }) return
        for (p in places.drop(1)) {
            if (p.kind == Player.Kind.EMPTY) p.name = botName()
            // somebody who has come and disappeared may still return to his seat
            if (!p.human || !heardLately(p)) p.kind = Player.Kind.BOT
        }
        phase = Phase.SEED
        if (!deal()) step()
    }

    private fun botName(): String {
        var k = 1
        while (places.any { it.name == "Bot $k" }) k++
        return "Bot $k"
    }

    /** Two guests change seats before the game: who sits opposite the host is his partner. */
    @Synchronized
    fun swap(a: Int, b: Int) {
        if (phase != Phase.LOBBY || a == b || a !in 1 until n || b !in 1 until n) return
        places[a] = places[b].also { places[b] = places[a] }
        step()
    }

    override fun clock() {
        if (n == 2 || gone != null) return
        if (phase != Phase.LOBBY) for (i in 1 until n) {
            val p = places[i]
            // after a restart nobody has been heard yet
            if (p.human && p.heard == NEVER) p.heard = now - SILENT_MS
            if (p.human && now - p.heard > REPLACE_MS && (1 until n).any { it != i && places[it].human && heardLately(places[it]) }) {
                replace(i, true)
                stateId++
                urge()
            }
        }
        if ((phase == Phase.ROUND_END || phase == Phase.GAME_END) && places[0].ready && now - endedAt > WAIT_READY_MS) goOn(force = true)
    }

    // ------------------------------------------------------------------ the game
    /** Deals when every guest has given his seed. */
    private fun deal(): Boolean {
        if (phase != Phase.SEED || places.drop(1).any { it.human && it.seed.isEmpty() }) return false
        lay()
        step()
        return true
    }

    private fun seeds() = places.drop(1).map { it.seed }

    private fun lay() {
        val r = rules.deal(FairDeck.deck(hostSeed, seeds().fold(ByteArray(0)) { a, b -> a + b }, game, roundNo, rules.pack), firstLeader())
        round = r
        moves.clear()
        firstEvent = nextEvent
        phase = Phase.PLAY
        note(r.opening())
        botAt = now + BOT_AFTER_TRICK_MS + 1200
        botIndex = -1
    }

    private fun note(heard: List<List<Act>>) {
        val id = nextEvent
        for (v in 0 until n) {
            heard[v].forEachIndexed { i, e -> places[v].events.add(NumberedEv(id + i, e)) }
            trim(places[v].events)
        }
        nextEvent = id + heard[0].size
    }

    private fun make(m: Move) {
        val r = round ?: return
        val seen = r.play(m)
        note(seen)
        moves.add(m)
        // more than one movement takes longer to look at
        botAt = now + if (seen[0].size > 1) BOT_AFTER_TRICK_MS else BOT_MS
        if (!r.over) return
        rules.add(totals, r)
        for (p in places) p.ready = false
        endedAt = now
        phase = if (rules.finished(totals)) Phase.GAME_END else Phase.ROUND_END
        if (phase == Phase.GAME_END) goats[kozel()]++
    }

    /** Everybody has pressed "next"; at a bigger table the ones without connection are not waited for. */
    private fun goOn(force: Boolean = false): Boolean {
        if (phase != Phase.ROUND_END && phase != Phase.GAME_END || !places[0].ready) return false
        if (!force && places.drop(1).any { it.human && !it.ready && (n == 2 || heardLately(it)) }) return false
        if (phase == Phase.GAME_END) {
            game++
            roundNo = 1
            totals.fill(0)
        } else {
            roundNo++
        }
        for (p in places) {
            p.ready = false
            p.seed = ByteArray(0)
        }
        hostSeed = FairDeck.newSeed()
        phase = Phase.SEED
        if (!deal()) step()
        return true
    }

    @Synchronized
    override fun play(m: Move) {
        val r = round ?: return
        if (phase != Phase.PLAY || r.turn != 0 || gone != null || !r.legal(m)) return
        make(m)
        step()
    }

    @Synchronized
    override fun ready() {
        if (places[0].ready || phase != Phase.ROUND_END && phase != Phase.GAME_END) return
        places[0].ready = true
        if (!goOn()) step()
    }

    @Synchronized
    override fun react(i: Int) {
        // the quick word of the host reaches everybody with the next state
        stateId++
        super.react(i)
    }

    @Synchronized
    override fun botTask(time: Long): BotTask? {
        now = maxOf(now, time)
        val r = round ?: return null
        if (phase != Phase.PLAY || gone != null || places[r.turn].kind != Player.Kind.BOT || now < botAt) return null
        // one thought for one move; if it has got lost, another one later
        if (botIndex == moves.size && now - botSince < 9000) return null
        botIndex = moves.size
        botSince = now
        return BotTask(Wire.key(game, roundNo), moves.size, r.copy())
    }

    @Synchronized
    override fun botMove(t: BotTask, m: Move) {
        val r = round ?: return
        if (phase != Phase.PLAY || t.key != Wire.key(game, roundNo) || t.index != moves.size || places[r.turn].kind != Player.Kind.BOT || !r.legal(m)) return
        make(m)
        step()
    }

    // ------------------------------------------------------------------ messages
    override fun letters(): List<ByteArray> {
        val out = ArrayList<ByteArray>()
        for ((id, pub) in refused) keys.with(pub)?.let { out.add(letter(id, it, message(1, true))) }
        refused.clear()
        for (i in 1 until n) {
            val p = places[i]
            val key = p.key
            if (p.id == 0L || key == null) continue
            val since = if (p.sentAt == NEVER) Long.MAX_VALUE else now - p.sentAt
            if (!p.dirty && since < (if (heardLately(p) && p.state != stateId) REPEAT_MS else BEAT_MS)) continue
            p.dirty = false
            p.sentAt = now
            out.add(letter(p.id, key, message(i, false)))
        }
        return out
    }

    private fun letter(id: Long, key: SecretKeySpec, m: HostMsg) = room.seal(Wire.write(Envelope(id, keys.pub, true, Aes.seal(key, Wire.write(m), toHost = false))), toHost = false)

    private fun message(seat: Int, busy: Boolean): HostMsg {
        val table = if (phase == Phase.LOBBY || phase == Phase.SEED || busy) null else round
        fun order(a: List<Int>) = a.toIntArray()
        return HostMsg(
            hostId = hostId, left = left, busy = busy, stateId = stateId, ackMove = places[seat].ackMove, rules = rules, seat = seat,
            players = if (busy) emptyList() else people(seat), game = game, round = roundNo, phase = phase,
            commit = if (phase == Phase.LOBBY) ByteArray(0) else FairDeck.commit(hostSeed, game, roundNo),
            view = table?.look(seat), moveIndex = moves.size,
            events = if (busy) emptyList() else ArrayList(places[seat].events),
            totals = order(turned(totals, seat)), goats = order(turned(goats, seat)),
            result = if (table != null && table.over) WireResult(
                order(turned(IntArray(4) { if (it < sides) table.points(it) else 0 }, seat)), order(turned(IntArray(4) { if (it < sides) table.gain(it) else 0 }, seat)),
                if (table.bura < 0) -1 else (table.bura - seat + n) % n, hostSeed, seeds(), firstLeader(), ArrayList(moves),
            ) else null,
        )
    }

    @Synchronized
    override fun save(): ByteArray? {
        if (left || gone != null || (1 until n).none { places[it].id != 0L }) return null
        val b = ByteArrayOutputStream()
        val o = DataOutputStream(b)
        o.writeByte(MARK)
        o.writeUTF(room.code)
        with(Wire) { o.rules(rules) }
        o.writeLong(hostId)
        o.bytes(keys.encoded())
        o.bytes(keys.pub)
        for (p in places) {
            o.writeByte(p.kind.ordinal)
            o.writeLong(p.id)
            o.bytes(p.pub)
            o.writeUTF(p.name)
            o.writeInt(p.ackMove)
            o.bytes(p.seed)
            o.writeBoolean(p.ready)
            o.writeInt(p.reactId)
            o.writeByte(p.react)
        }
        o.writeInt(stateId)
        o.writeInt(game)
        o.writeInt(roundNo)
        o.writeByte(phase.ordinal)
        o.bytes(hostSeed)
        o.writeInt(firstEvent)
        o.writeInt(nextEvent)
        for (x in totals + goats) o.writeInt(x)
        o.writeInt(reactOutId)
        o.writeByte(reactOut)
        val played = if (phase == Phase.LOBBY || phase == Phase.SEED) emptyList() else moves
        o.writeInt(played.size)
        for (m in played) o.move(m)
        return b.toByteArray()
    }

    companion object {
        internal const val MARK = 5

        internal fun read(i: DataInputStream, name: String, changed: (OnlineState) -> Unit): HostSession {
            val code = i.readUTF()
            val s = HostSession(Room(code), name, with(Wire) { i.rules() }, changed)
            s.hostId = i.readLong()
            s.keys = PairKeys.of(i.bytes(), i.bytes())
            for ((k, p) in s.places.withIndex()) {
                p.kind = Player.Kind.entries[i.readUnsignedByte()]
                p.id = i.readLong()
                p.pub = i.bytes()
                p.name = i.readUTF()
                p.ackMove = i.readInt()
                p.seed = i.bytes()
                p.ready = i.readBoolean()
                p.reactId = i.readInt()
                p.react = i.readUnsignedByte()
                if (k > 0 && p.id != 0L) p.key = checkNotNull(s.keys.with(p.pub))
                p.sealed = p.key != null
            }
            // the last messages may have been sent after the last save
            s.stateId = i.readInt() + 1000
            s.game = i.readInt()
            s.roundNo = i.readInt()
            val phase = Phase.entries[i.readUnsignedByte()]
            s.hostSeed = i.bytes()
            s.firstEvent = i.readInt()
            val next = i.readInt()
            val sums = IntArray(8) { i.readInt() }
            s.reactOutId = i.readInt()
            s.reactOut = i.readUnsignedByte()
            val moves = List(i.readInt().also { check(it in 0..5000) }) { i.move() }
            val ready = s.places.map { it.ready }
            s.nextEvent = s.firstEvent
            if (phase != Phase.LOBBY && phase != Phase.SEED) {
                s.lay()
                for (m in moves) {
                    val r = s.round
                    check(r != null && r.legal(m))
                    s.make(m)
                }
            }
            s.nextEvent = next
            s.phase = phase
            for (k in 0 until 4) {
                s.totals[k] = sums[k]
                s.goats[k] = sums[k + 4]
            }
            for ((k, p) in s.places.withIndex()) p.ready = ready[k]
            s.endedAt = 0L
            s.botAt = NEVER
            return s
        }
    }
}

/** The phone of a friend: shows what the host tells and sends moves. */
class GuestSession(room: Room, name: String, changed: (OnlineState) -> Unit) : Session(room, name, changed) {
    override val host get() = false
    private var guestId = newId()
    private var keys = PairKeys.new()
    private var hostPub = ByteArray(0)
    private var key: SecretKeySpec? = null
    private var hostId = 0L
    private var msg: HostMsg? = null
    private var busy = false
    private var gone: String? = null
    private var heard = NEVER
    private var sentAt = NEVER
    private var dirty = true
    private var moveId = 0
    private var pending: WireMove? = null
    private var readyKey = 0
    private var seedGame = 0
    private var seedRound = 0
    private var seed = ByteArray(0)
    private var commit = ByteArray(0)
    private var fair: Boolean? = null
    private var fairKey = 0
    /** What the host has shown at each moment of the round, to be compared with the true cards afterwards. */
    private val seen = HashMap<Int, Look>()

    private fun hostOnline() = heard != NEVER && now - heard < SILENT_MS

    override fun urge() {
        dirty = true
    }

    private fun hurry(): Boolean {
        val m = msg ?: return true
        return pending != null || m.phase == Phase.SEED || readyKey == Wire.key(m.game, m.round) && !m.players[0].ready || !hostOnline()
    }

    override fun build(): OnlineState {
        val m = msg
        val stage = when {
            gone != null -> Stage.LEFT
            otherVersion -> Stage.VERSION
            busy -> Stage.BUSY
            m == null -> Stage.JOINING
            m.phase == Phase.LOBBY -> Stage.LOBBY
            m.phase == Phase.SEED -> Stage.SHUFFLING
            m.phase == Phase.PLAY -> Stage.PLAYING
            m.phase == Phase.ROUND_END -> Stage.ROUND_END
            else -> Stage.GAME_END
        }
        if (m == null) return OnlineState(stage, room.code, false, gone = gone ?: "")
        val silent = !hostOnline()
        return OnlineState(
            stage = stage, code = room.code, host = false,
            players = m.players.mapIndexed { i, p ->
                when {
                    i == 0 -> p.copy(name = name, away = absent, online = true, ready = p.ready || readyKey == Wire.key(m.game, m.round), reactId = reactOutId, react = reactOut)
                    // the host is the one this phone talks to
                    i == m.players.size - m.seat && silent -> p.copy(online = false)
                    else -> p
                }
            },
            rules = m.rules, look = m.view, game = m.game, round = m.round, events = m.events, totals = m.totals.toList(), goats = m.goats.toList(),
            result = m.result?.let { r ->
                // the same side for everybody: the host counts from his own seat
                val his = IntArray(4)
                for (i in m.totals.indices) his[side(m, i)] = m.totals[i]
                val kozel = if (m.phase != Phase.GAME_END) -1 else m.rules.loser(his).let { k -> m.totals.indices.first { side(m, it) == k } }
                RoundResult(r.points.toList(), r.penalties.toList(), r.bura, kozel, fair)
            },
            sending = pending != null, gone = gone ?: "", hostSeat = m.players.size - m.seat,
        )
    }

    /** Side at the table of the host for a side as it is seen from here. */
    private fun side(m: HostMsg, mine: Int) = if (m.rules.teams) (m.seat + mine) % 2 else (m.seat + mine) % m.players.size

    override fun hear(plain: ByteArray) {
        val e = Wire.open(plain)
        if (e.guestId != guestId) return
        // the one who has given me a seat is the host; another guest who knows the code can not take his place
        if (hostPub.isNotEmpty() && !hostPub.contentEquals(e.pub)) return
        val k = key ?: keys.with(e.pub) ?: return
        val m = Wire.readHost(Aes.open(k, e.body, toHost = false) ?: return)
        otherVersion = false
        if (m.busy) {
            if (msg == null) {
                busy = true
                update(false)
            }
            return
        }
        val old = msg
        // a late message about the past
        if (old != null && m.hostId == hostId && m.stateId < old.stateId) return
        hostPub = e.pub
        key = k
        busy = false
        heard = now
        if (m.left) {
            gone = m.players[m.players.size - m.seat].name
            update(false)
            return
        }
        if (m.hostId != hostId) {
            hostId = m.hostId
            pending = null
            readyKey = 0
        }
        if (m.phase == Phase.SEED && (m.game != seedGame || m.round != seedRound || !m.commit.contentEquals(commit))) {
            seedGame = m.game
            seedRound = m.round
            commit = m.commit
            seed = FairDeck.newSeed()
            seen.clear()
            fair = null
        }
        val v = m.view
        if (v != null && m.game == seedGame && m.round == seedRound) seen[m.moveIndex] = v
        pending?.let { if (m.ackMove >= it.id) pending = null }
        msg = m
        val r = m.result
        if (r != null && fairKey != Wire.key(m.game, m.round)) {
            fairKey = Wire.key(m.game, m.round)
            fair = check(m, r)
        }
        val fresh = old == null || old.stateId != m.stateId
        update(fresh)
    }

    /** Plays the finished round again from the seeds and compares it with everything the host has shown. */
    private fun check(m: HostMsg, r: WireResult): Boolean? {
        // after a restart in the middle of a round, or when a bot has played before me, the promise of the host is not known
        if (m.game != seedGame || m.round != seedRound || commit.isEmpty()) return null
        val n = m.players.size
        if (r.seeds.size != n - 1 || r.firstLeader !in 0 until n) return false
        // a bot was sitting here when the cards were shuffled
        if (r.seeds[m.seat - 1].isEmpty()) return null
        if (!FairDeck.commit(r.hostSeed, m.game, m.round).contentEquals(commit) || !r.seeds[m.seat - 1].contentEquals(seed)) return false
        val round = m.rules.deal(FairDeck.deck(r.hostSeed, r.seeds.fold(ByteArray(0)) { a, b -> a + b }, m.game, m.round, m.rules.pack), r.firstLeader)
        for (i in 0..r.moves.size) {
            val s = seen[i]
            if (s != null && s != round.look(m.seat)) return false
            if (i == r.moves.size) break
            val x = r.moves[i]
            if (!round.legal(x)) return false
            round.apply(x)
        }
        return round.over && r.points.indices.all { r.points[it] == round.points(side(m, it)) }
    }

    @Synchronized
    override fun play(m: Move) {
        val h = msg ?: return
        val v = h.view ?: return
        if (h.phase != Phase.PLAY || pending != null || !v.allows(m)) return
        pending = WireMove(maxOf(moveId, h.ackMove) + 1, h.game, h.round, h.moveIndex, m)
        moveId = pending?.id ?: moveId
        update()
    }

    @Synchronized
    override fun ready() {
        val m = msg ?: return
        if (m.phase != Phase.ROUND_END && m.phase != Phase.GAME_END) return
        readyKey = Wire.key(m.game, m.round)
        update()
    }

    override fun letters(): List<ByteArray> {
        val since = if (sentAt == NEVER) Long.MAX_VALUE else now - sentAt
        if (!dirty && since < (if (hurry()) REPEAT_MS else BEAT_MS)) return emptyList()
        dirty = false
        sentAt = now
        val body = Wire.write(
            GuestMsg(
                name = name, away = absent, left = left, lastState = msg?.stateId ?: 0, seedGame = seedGame, seedRound = seedRound, seed = seed,
                readyKey = readyKey, move = pending, reactId = reactOutId, react = reactOut,
            )
        )
        // the very first words go before the key of the host is known; there is nothing secret in them
        val k = key
        return listOf(room.seal(Wire.write(Envelope(guestId, keys.pub, k != null, if (k == null) body else Aes.seal(k, body, toHost = true))), toHost = true))
    }

    @Synchronized
    override fun save(): ByteArray? {
        if (left || gone != null || msg == null) return null
        val b = ByteArrayOutputStream()
        val o = DataOutputStream(b)
        o.writeByte(MARK)
        o.writeUTF(room.code)
        o.writeLong(guestId)
        o.bytes(keys.encoded())
        o.bytes(keys.pub)
        o.writeInt(moveId)
        o.writeInt(reactOutId)
        o.writeInt(seedGame)
        o.writeInt(seedRound)
        o.bytes(seed)
        o.bytes(commit)
        o.bytes(hostPub)
        return b.toByteArray()
    }

    companion object {
        internal const val MARK = 4

        internal fun read(i: DataInputStream, name: String, changed: (OnlineState) -> Unit): GuestSession {
            val s = GuestSession(Room(i.readUTF()), name, changed)
            s.guestId = i.readLong()
            s.keys = PairKeys.of(i.bytes(), i.bytes())
            s.moveId = i.readInt()
            s.reactOutId = i.readInt()
            s.seedGame = i.readInt()
            s.seedRound = i.readInt()
            s.seed = i.bytes()
            s.commit = i.bytes()
            s.hostPub = i.bytes()
            s.key = s.keys.with(s.hostPub)
            return s
        }
    }
}
