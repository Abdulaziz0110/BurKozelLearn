package uz.burkozel.online

import uz.burkozel.engine.Ai
import uz.burkozel.engine.Ev
import uz.burkozel.engine.Events
import uz.burkozel.engine.Move
import uz.burkozel.engine.Round
import uz.burkozel.engine.TableView
import uz.burkozel.online.Wire.bytes
import uz.burkozel.online.Wire.move
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException
import java.util.concurrent.ThreadLocalRandom

enum class Stage {
    /** The host waits for his friend. */
    WAITING,
    /** The guest looks for the host. */
    JOINING,
    /** Both are here, the cards are being shuffled. */
    SHUFFLING,
    PLAYING,
    ROUND_END,
    GAME_END,
    /** The friend has left the game. */
    LEFT,
    /** Two others are playing with this code. */
    BUSY,
    /** The friend has a different version of the application. */
    VERSION,
}

/** The friend at the other end. */
data class Friend(val name: String, val away: Boolean, val online: Boolean)

/** End of a round; index 0 is always "me". fair = the deck has been checked, null while the friend's phone checks it. */
data class RoundResult(val points: List<Int>, val penalties: List<Int>, val bura: Int, val kozel: Int, val fair: Boolean?)

/** Everything the screen has to show. */
data class OnlineState(
    val stage: Stage,
    val code: String,
    val host: Boolean,
    val friend: Friend? = null,
    val view: TableView? = null,
    val game: Int = 1,
    val round: Int = 0,
    val events: List<NumberedEv> = emptyList(),
    val totals: List<Int> = listOf(0, 0),
    val wins: List<Int> = listOf(0, 0),
    val result: RoundResult? = null,
    val meReady: Boolean = false,
    val friendReady: Boolean = false,
    /** My move is on its way to the host. */
    val sending: Boolean = false,
    val reactId: Int = 0,
    val react: Int = 0,
)

/**
 * One side of an online game. All methods may be called from any thread. The session neither sleeps nor touches the network:
 * whoever drives it asks [outgoing] for the next message and hands over the received ones.
 */
abstract class Session internal constructor(val room: Room, name: String, private val changed: (OnlineState) -> Unit) {
    protected val name = Wire.cleanName(name)
    protected var now = 0L
    protected var heard = NEVER
    protected var sentAt = NEVER
    protected var dirty = true
    protected var absent = false
    protected var left = false
    protected var friendLeft = false
    protected var otherVersion = false
    protected var friendName = ""
    protected var friendAway = false
    protected var reactOut = 0
    protected var reactOutId = 0
    protected var reactIn = 0
    protected var reactInId = 0
    private var last: OnlineState? = null

    abstract val host: Boolean

    /** Called when there is something to send right now. */
    var onDirty: () -> Unit = {}

    protected fun friendOnline() = heard != NEVER && now - heard < SILENT_MS

    protected abstract fun build(): OnlineState
    protected abstract fun hear(plain: ByteArray)
    protected abstract fun speak(): ByteArray
    /** Something has not been confirmed yet, so it must be repeated soon. */
    protected abstract fun hurry(): Boolean
    protected open fun silent(): Boolean = false

    /** What has to be stored to continue after the application has been closed; null when there is nothing to continue. */
    abstract fun save(): ByteArray?

    abstract fun play(m: Move)
    abstract fun ready()

    @get:Synchronized
    val state: OnlineState get() = last ?: build().also { last = it }

    protected fun update(urgent: Boolean = true) {
        val s = build()
        if (urgent) dirty = true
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

    /** Lets the clock run while there is no connection: the friend may have gone silent. */
    @Synchronized
    fun tick(time: Long) {
        now = maxOf(now, time)
        update(false)
    }

    /** A connection has appeared: say everything again at once. */
    @Synchronized
    fun connected() {
        dirty = true
    }

    /** The next message if it is time for one. */
    @Synchronized
    fun outgoing(time: Long): ByteArray? {
        tick(time)
        if (left || silent()) return null
        val since = if (sentAt == NEVER) Long.MAX_VALUE else now - sentAt
        if (!dirty && since < (if (hurry()) REPEAT_MS else BEAT_MS)) return null
        dirty = false
        sentAt = now
        return room.seal(speak(), toHost = !host)
    }

    @Synchronized
    fun react(i: Int) {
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

    /** Leaves for good; returns the farewell message. */
    @Synchronized
    fun leave(): ByteArray? {
        if (left) return null
        left = true
        return if (silent()) null else room.seal(speak(), toHost = !host)
    }

    companion object {
        internal const val NEVER = Long.MIN_VALUE
        const val REPEAT_MS = 1200L
        const val BEAT_MS = 4000L
        /** Without a word for this long the friend is shown as disconnected. */
        const val SILENT_MS = 11_000L
        const val KOZEL = 12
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
        }
    }
}

/** The phone that keeps the cards and watches over the rules. The host is player 0 of the round, the guest is player 1. */
class HostSession(room: Room, name: String, changed: (OnlineState) -> Unit) : Session(room, name, changed) {
    override val host get() = true
    private var hostId = newId()
    private var guestId = 0L
    private var busyFor = 0L
    private var guestState = 0
    private var stateId = 1
    private var ackMove = 0
    private var game = 1
    private var roundNo = 1
    private var phase = Phase.SEED
    private var hostSeed = FairDeck.newSeed()
    private var guestSeed = ByteArray(0)
    private var round: Round? = null
    private val moves = ArrayList<Move>()
    private val mine = ArrayList<NumberedEv>()
    private val theirs = ArrayList<NumberedEv>()
    private var firstEvent = 0
    private var nextEvent = 0
    private val totals = IntArray(2)
    private val wins = IntArray(2)
    private var hostReady = false
    private var guestReady = false

    /** The first move goes round, exactly as in the game with bots. */
    private fun firstLeader() = (game + roundNo) % 2

    override fun silent() = guestId == 0L && busyFor == 0L

    override fun hurry() = busyFor != 0L || friendOnline() && guestState != stateId

    override fun build(): OnlineState {
        val r = round
        val stage = when {
            friendLeft -> Stage.LEFT
            otherVersion -> Stage.VERSION
            guestId == 0L -> Stage.WAITING
            phase == Phase.SEED -> Stage.SHUFFLING
            phase == Phase.PLAY -> Stage.PLAYING
            phase == Phase.ROUND_END -> Stage.ROUND_END
            else -> Stage.GAME_END
        }
        return OnlineState(
            stage = stage, code = room.code, host = true,
            friend = if (guestId == 0L) null else Friend(friendName, friendAway, friendOnline()),
            view = r?.let { TableView.of(it, 0) }, game = game, round = roundNo, events = ArrayList(mine),
            totals = totals.toList(), wins = wins.toList(),
            result = if (r != null && r.over && phase != Phase.SEED) RoundResult(
                List(2) { r.sidePoints(it) }, List(2) { r.penalty(it) }, r.buraPlayer, kozel(), null
            ) else null,
            meReady = hostReady, friendReady = guestReady, reactId = reactInId, react = reactIn,
        )
    }

    private fun kozel() = if (phase == Phase.GAME_END) (if (totals[0] >= KOZEL) 0 else 1) else -1

    private fun step() {
        stateId++
        update()
    }

    override fun hear(plain: ByteArray) {
        val m = Wire.readGuest(plain)
        if (guestId != 0L && m.guestId != guestId) {
            // somebody else knows the code: the seat is free only when the friend has disappeared
            if (friendOnline() || friendLeft) {
                if (!m.left) {
                    busyFor = m.guestId
                    dirty = true
                    onDirty()
                }
                return
            }
            guestId = 0L
        }
        otherVersion = false
        if (guestId == 0L) {
            if (m.left) return
            guestId = m.guestId
            guestState = 0
            ackMove = 0
            reactInId = 0
            stateId++
        }
        busyFor = 0L
        heard = now
        if (m.left) {
            friendLeft = true
            update()
            return
        }
        var news = m.name != friendName || m.away != friendAway
        friendName = m.name
        friendAway = m.away
        if (m.lastState in (guestState + 1)..stateId) guestState = m.lastState
        if (m.reactId > reactInId) {
            reactInId = m.reactId
            reactIn = m.react.coerceIn(0, REACTIONS - 1)
            news = true
        }
        if (phase == Phase.SEED && m.seedGame == game && m.seedRound == roundNo && m.seed.size == FairDeck.SEED) {
            guestSeed = m.seed
            deal()
            step()
            return
        }
        val w = m.move
        if (w != null && w.id > ackMove) {
            ackMove = w.id
            val r = round
            // a move for another moment (or one against the rules) is only confirmed: the guest then sees the true table
            if (phase == Phase.PLAY && r != null && w.game == game && w.round == roundNo && w.index == moves.size && r.turn == 1 && Ai.isLegal(r, 1, w.move)) make(w.move)
            step()
            return
        }
        if (m.readyKey == Wire.key(game, roundNo) && !guestReady && (phase == Phase.ROUND_END || phase == Phase.GAME_END)) {
            guestReady = true
            if (!goOn()) step()
            return
        }
        // only for the screen: the guest does not need an answer
        if (news) update(false)
        if (guestState != stateId && now - sentAt > REPEAT_MS / 2) {
            dirty = true
            onDirty()
        }
    }

    private fun deal() {
        val r = Round()
        r.dealFixed(FairDeck.deck(hostSeed, guestSeed, game, roundNo), 2, false, firstLeader())
        round = r
        moves.clear()
        firstEvent = nextEvent
        phase = Phase.PLAY
        val e = Events.deal(r)
        note(listOf(e, e))
    }

    private fun note(heard: List<List<Ev>>) {
        val id = nextEvent
        heard[0].forEachIndexed { i, e -> mine.add(NumberedEv(id + i, e)) }
        heard[1].forEachIndexed { i, e -> theirs.add(NumberedEv(id + i, e)) }
        nextEvent = id + heard[0].size
        trim(mine)
        trim(theirs)
    }

    private fun make(m: Move) {
        val r = round ?: return
        note(Events.apply(r, m))
        moves.add(m)
        if (!r.over) return
        for (i in 0..1) totals[i] += r.penalty(i)
        hostReady = false
        guestReady = false
        phase = if (totals.any { it >= KOZEL }) Phase.GAME_END else Phase.ROUND_END
        if (phase == Phase.GAME_END) wins[1 - kozel()]++
    }

    /** Both have pressed "next". */
    private fun goOn(): Boolean {
        if (!hostReady || !guestReady) return false
        if (phase == Phase.GAME_END) {
            game++
            roundNo = 1
            totals.fill(0)
        } else {
            roundNo++
        }
        hostReady = false
        guestReady = false
        hostSeed = FairDeck.newSeed()
        guestSeed = ByteArray(0)
        phase = Phase.SEED
        step()
        return true
    }

    @Synchronized
    override fun play(m: Move) {
        val r = round ?: return
        if (phase != Phase.PLAY || r.turn != 0 || !Ai.isLegal(r, 0, m)) return
        make(m)
        step()
    }

    @Synchronized
    override fun ready() {
        if (hostReady || phase != Phase.ROUND_END && phase != Phase.GAME_END) return
        hostReady = true
        if (!goOn()) step()
    }

    override fun speak(): ByteArray {
        val busy = busyFor
        busyFor = 0L
        val table = if (phase == Phase.SEED || busy != 0L) null else round
        return Wire.write(
            HostMsg(
                hostId = hostId, guestId = if (busy != 0L) busy else guestId, name = name, away = absent, left = left, busy = busy != 0L,
                stateId = stateId, ackMove = ackMove, game = game, round = roundNo, phase = phase,
                commit = FairDeck.commit(hostSeed, game, roundNo),
                view = table?.let { TableView.of(it, 1) },
                moveIndex = moves.size,
                events = if (busy != 0L) emptyList() else ArrayList(theirs),
                totals = intArrayOf(totals[1], totals[0]), wins = intArrayOf(wins[1], wins[0]),
                result = if (table != null && table.over) WireResult(
                    intArrayOf(table.sidePoints(1), table.sidePoints(0)), intArrayOf(table.penalty(1), table.penalty(0)),
                    if (table.buraPlayer < 0) -1 else 1 - table.buraPlayer, hostSeed, guestSeed, firstLeader(), ArrayList(moves),
                ) else null,
                hostReady = hostReady, guestReady = guestReady, reactId = reactOutId, react = reactOut,
            )
        )
    }

    @Synchronized
    override fun save(): ByteArray? {
        if (left || friendLeft || guestId == 0L) return null
        val b = ByteArrayOutputStream()
        val o = DataOutputStream(b)
        o.writeByte(MARK)
        o.writeUTF(room.code)
        o.writeLong(hostId)
        o.writeLong(guestId)
        o.writeUTF(friendName)
        o.writeInt(stateId)
        o.writeInt(ackMove)
        o.writeInt(game)
        o.writeInt(roundNo)
        o.writeByte(phase.ordinal)
        o.bytes(hostSeed)
        o.bytes(guestSeed)
        o.writeInt(firstEvent)
        o.writeInt(nextEvent)
        for (x in totals + wins) o.writeInt(x)
        o.writeBoolean(hostReady)
        o.writeBoolean(guestReady)
        o.writeInt(reactOutId)
        o.writeInt(reactInId)
        o.writeInt(if (phase == Phase.SEED) 0 else moves.size)
        if (phase != Phase.SEED) for (m in moves) o.move(m)
        return b.toByteArray()
    }

    companion object {
        internal const val MARK = 1

        internal fun read(i: DataInputStream, name: String, changed: (OnlineState) -> Unit): HostSession {
            val s = HostSession(Room(i.readUTF()), name, changed)
            s.hostId = i.readLong()
            s.guestId = i.readLong()
            s.friendName = i.readUTF()
            // the last messages may have been sent after the last save
            s.stateId = i.readInt() + 1000
            s.ackMove = i.readInt()
            s.game = i.readInt()
            s.roundNo = i.readInt()
            val phase = Phase.entries[i.readUnsignedByte()]
            s.hostSeed = i.bytes()
            s.guestSeed = i.bytes()
            s.firstEvent = i.readInt()
            val next = i.readInt()
            val sums = IntArray(4) { i.readInt() }
            val ready = BooleanArray(2) { i.readBoolean() }
            s.reactOutId = i.readInt()
            s.reactInId = i.readInt()
            val moves = List(i.readInt()) { i.move() }
            s.nextEvent = s.firstEvent
            if (phase != Phase.SEED) {
                s.deal()
                for (m in moves) {
                    val r = s.round
                    check(r != null && Ai.isLegal(r, r.turn, m))
                    s.make(m)
                }
            }
            s.nextEvent = next
            s.phase = phase
            for (k in 0..1) {
                s.totals[k] = sums[k]
                s.wins[k] = sums[k + 2]
            }
            s.hostReady = ready[0]
            s.guestReady = ready[1]
            return s
        }
    }
}

/** The phone of the friend: shows what the host tells and sends moves. */
class GuestSession(room: Room, name: String, changed: (OnlineState) -> Unit) : Session(room, name, changed) {
    override val host get() = false
    private var guestId = newId()
    private var hostId = 0L
    private var msg: HostMsg? = null
    private var busy = false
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
    private val seen = HashMap<Int, TableView>()

    override fun hurry(): Boolean {
        val m = msg ?: return true
        return pending != null || m.phase == Phase.SEED || (readyKey == Wire.key(m.game, m.round) && !m.guestReady) || !friendOnline()
    }

    override fun build(): OnlineState {
        val m = msg
        val stage = when {
            friendLeft -> Stage.LEFT
            otherVersion -> Stage.VERSION
            busy -> Stage.BUSY
            m == null -> Stage.JOINING
            m.phase == Phase.SEED -> Stage.SHUFFLING
            m.phase == Phase.PLAY -> Stage.PLAYING
            m.phase == Phase.ROUND_END -> Stage.ROUND_END
            else -> Stage.GAME_END
        }
        return OnlineState(
            stage = stage, code = room.code, host = false,
            friend = if (m == null) null else Friend(friendName, friendAway, friendOnline()),
            view = m?.view, game = m?.game ?: 1, round = m?.round ?: 0, events = m?.events ?: emptyList(),
            totals = m?.totals?.toList() ?: listOf(0, 0), wins = m?.wins?.toList() ?: listOf(0, 0),
            result = m?.result?.let { r ->
                val kozel = if (m.phase == Phase.GAME_END) (if (m.totals[0] >= KOZEL) 0 else 1) else -1
                RoundResult(r.points.toList(), r.penalties.toList(), r.bura, kozel, fair)
            },
            meReady = m != null && (m.guestReady || readyKey == Wire.key(m.game, m.round)), friendReady = m?.hostReady ?: false,
            sending = pending != null, reactId = reactInId, react = reactIn,
        )
    }

    override fun hear(plain: ByteArray) {
        val m = Wire.readHost(plain)
        if (m.guestId != guestId) return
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
        busy = false
        heard = now
        friendName = m.name
        friendAway = m.away
        if (m.left) {
            friendLeft = true
            update(false)
            return
        }
        if (m.hostId != hostId) {
            hostId = m.hostId
            pending = null
            readyKey = 0
            reactInId = 0
        }
        if (m.reactId > reactInId) {
            reactInId = m.reactId
            reactIn = m.react.coerceIn(0, REACTIONS - 1)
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

    /** Plays the finished round again from the two seeds and compares it with everything the host has shown. */
    private fun check(m: HostMsg, r: WireResult): Boolean? {
        // after a restart in the middle of a round the promise of the host is not known
        if (m.game != seedGame || m.round != seedRound || commit.isEmpty()) return null
        if (!FairDeck.commit(r.hostSeed, m.game, m.round).contentEquals(commit) || !r.guestSeed.contentEquals(seed)) return false
        if (r.firstLeader !in 0..1) return false
        val round = Round()
        round.dealFixed(FairDeck.deck(r.hostSeed, r.guestSeed, m.game, m.round), 2, false, r.firstLeader)
        for (i in 0..r.moves.size) {
            val s = seen[i]
            if (s != null && s != TableView.of(round, 1)) return false
            if (i == r.moves.size) break
            val x = r.moves[i]
            if (!Ai.isLegal(round, round.turn, x)) return false
            Ai.apply(round, round.turn, x)
        }
        return round.over && r.points[0] == round.sidePoints(1) && r.points[1] == round.sidePoints(0)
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

    override fun speak(): ByteArray = Wire.write(
        GuestMsg(
            guestId = guestId, name = name, away = absent, left = left, lastState = msg?.stateId ?: 0,
            seedGame = seedGame, seedRound = seedRound, seed = seed, readyKey = readyKey, move = pending,
            reactId = reactOutId, react = reactOut,
        )
    )

    @Synchronized
    override fun save(): ByteArray? {
        if (left || friendLeft || msg == null) return null
        val b = ByteArrayOutputStream()
        val o = DataOutputStream(b)
        o.writeByte(MARK)
        o.writeUTF(room.code)
        o.writeLong(guestId)
        o.writeInt(moveId)
        o.writeInt(reactOutId)
        o.writeInt(seedGame)
        o.writeInt(seedRound)
        o.bytes(seed)
        o.bytes(commit)
        return b.toByteArray()
    }

    companion object {
        internal const val MARK = 2

        internal fun read(i: DataInputStream, name: String, changed: (OnlineState) -> Unit): GuestSession {
            val s = GuestSession(Room(i.readUTF()), name, changed)
            s.guestId = i.readLong()
            s.moveId = i.readInt()
            s.reactOutId = i.readInt()
            s.seedGame = i.readInt()
            s.seedRound = i.readInt()
            s.seed = i.bytes()
            s.commit = i.bytes()
            return s
        }
    }
}
