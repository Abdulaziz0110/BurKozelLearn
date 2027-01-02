package uz.burkozel.online

import uz.burkozel.engine.Ev
import uz.burkozel.engine.Move
import uz.burkozel.engine.TableView
import uz.burkozel.games.Act
import uz.burkozel.games.Board
import uz.burkozel.games.Flow
import uz.burkozel.games.Kind
import uz.burkozel.games.Look
import uz.burkozel.games.Rules
import uz.burkozel.games.Shift
import uz.burkozel.games.Spot
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException

/** An event with its number in the whole session. */
data class NumberedEv(val id: Int, val act: Act) {
    /** The same in Burkozel. */
    val ev: Ev get() = act as Ev
}

internal enum class Phase { LOBBY, SEED, PLAY, ROUND_END, GAME_END }

/** A finished round. Points and penalties are turned to the reader (0 = his side), seeds and moves are as the host knows them. */
internal class WireResult(
    val points: IntArray,
    val penalties: IntArray,
    val bura: Int,
    val hostSeed: ByteArray,
    /** Seeds of the seats 1, 2, 3; empty for a bot. */
    val seeds: List<ByteArray>,
    val firstLeader: Int,
    val moves: List<Move>,
)

/** All that the host tells one guest, always complete: a lost or repeated message changes nothing. */
internal class HostMsg(
    val hostId: Long,
    val left: Boolean,
    val busy: Boolean,
    val stateId: Int,
    val ackMove: Int,
    val rules: Rules,
    /** Seat of the reader at the table of the host. */
    val seat: Int,
    /** Turned: the reader comes first. */
    val players: List<Player>,
    val game: Int,
    val round: Int,
    val phase: Phase,
    val commit: ByteArray,
    val view: Look?,
    val moveIndex: Int,
    val events: List<NumberedEv>,
    val totals: IntArray,
    val goats: IntArray,
    val result: WireResult?,
)

internal class GuestMsg(
    val name: String,
    val away: Boolean,
    val left: Boolean,
    val lastState: Int,
    val seedGame: Int,
    val seedRound: Int,
    val seed: ByteArray,
    val readyKey: Int,
    val move: WireMove?,
    val reactId: Int,
    val react: Int,
)

internal class WireMove(val id: Int, val game: Int, val round: Int, val index: Int, val move: Move)

/** The outside of a message: whose it is and the public key of the sender. The body is for one reader only. */
internal class Envelope(val guestId: Long, val pub: ByteArray, val secret: Boolean, val body: ByteArray)

internal class OldVersion(val theirs: Int) : IOException("version $theirs")

/** Compact binary form of the messages. The first byte is the version of the language. */
internal object Wire {
    const val VERSION = 3
    private const val MAX_NAME = 24

    fun key(game: Int, round: Int) = game * 1000 + round

    private inline fun write(f: DataOutputStream.() -> Unit): ByteArray {
        val b = ByteArrayOutputStream(512)
        DataOutputStream(b).f()
        return b.toByteArray()
    }

    private inline fun <T> read(b: ByteArray, f: DataInputStream.() -> T): T = DataInputStream(ByteArrayInputStream(b)).f()

    fun cleanName(s: String): String = s.filter { !it.isISOControl() }.trim().take(MAX_NAME)

    fun DataOutputStream.bytes(b: ByteArray) {
        require(b.size < 256) { "${b.size}" }
        writeByte(b.size)
        write(b)
    }

    fun DataInputStream.bytes(): ByteArray = ByteArray(readUnsignedByte()).also { readFully(it) }

    fun DataOutputStream.move(m: Move) {
        writeByte(m.type)
        writeLong(m.mask)
        writeByte(m.arg)
    }

    fun DataInputStream.move(): Move {
        val t = readUnsignedByte()
        if (t > Move.BURA) throw IOException("move $t")
        return Move(t, readLong(), readUnsignedByte())
    }

    private fun DataOutputStream.ints(a: IntArray) {
        writeByte(a.size)
        for (x in a) writeInt(x)
    }

    private fun DataInputStream.ints(): IntArray = IntArray(readUnsignedByte()) { readInt() }

    fun write(e: Envelope): ByteArray = write {
        writeByte(VERSION)
        writeLong(e.guestId)
        bytes(e.pub)
        writeBoolean(e.secret)
        write(e.body)
    }

    fun open(b: ByteArray): Envelope = read(b) {
        val v = readUnsignedByte()
        if (v != VERSION) throw OldVersion(v)
        Envelope(readLong(), bytes(), readBoolean(), readBytes())
    }

    private fun DataOutputStream.player(p: Player) {
        writeByte(p.kind.ordinal)
        writeUTF(cleanName(p.name))
        writeByte((if (p.away) 1 else 0) or (if (p.online) 2 else 0) or (if (p.ready) 4 else 0))
        writeInt(p.reactId)
        writeByte(p.react)
    }

    private fun DataInputStream.player(): Player {
        val kind = Player.Kind.entries.getOrNull(readUnsignedByte()) ?: throw IOException("player")
        val name = cleanName(readUTF())
        val f = readUnsignedByte()
        return Player(name, kind, f and 1 != 0, f and 2 != 0, f and 4 != 0, readInt(), readUnsignedByte())
    }

    fun DataOutputStream.rules(r: Rules) {
        writeByte(r.kind.ordinal)
        writeByte(r.n)
        writeBoolean(r.teams)
        writeByte(r.variant)
    }

    fun DataInputStream.rules(): Rules {
        val kind = Kind.entries.getOrNull(readUnsignedByte()) ?: throw IOException("game")
        val n = readUnsignedByte()
        val teams = readBoolean()
        if (n !in 2..4 || teams && n != 4) throw IOException("$n players")
        return Rules(kind, n, teams, readUnsignedByte())
    }

    private fun DataOutputStream.list(a: List<Int>) = ints(a.toIntArray())
    private fun DataInputStream.list() = ints().toList()

    private fun DataOutputStream.board(b: Board) {
        rules(Rules(b.kind, b.n, b.teams, b.variant))
        writeLong(b.hand)
        list(b.counts)
        writeByte(b.table.size)
        for (s in b.table) {
            writeByte(s.card)
            writeByte(s.slot)
            writeByte(s.layer)
        }
        for (x in intArrayOf(b.stock, b.open, b.heap, b.turn, b.sign)) writeByte(x)
        writeBoolean(b.over)
        list(b.piles)
        list(b.info)
        writeShort(b.moves.size)
        for (m in b.moves) move(m)
    }

    private fun DataInputStream.board(): Board {
        val r = rules()
        val hand = readLong()
        val counts = list()
        val table = List(readUnsignedByte()) { Spot(readByte().toInt(), readUnsignedByte(), readUnsignedByte()) }
        val x = IntArray(5) { readByte().toInt() }
        val over = readBoolean()
        val piles = list()
        val info = list()
        if (counts.size != r.n || piles.size != r.n || table.any { it.card >= 52 }) throw IOException("board")
        return Board(r.kind, r.n, r.teams, r.variant, hand, counts, table, x[0], x[1], piles, x[2], x[3], over, x[4], info, List(readUnsignedShort()) { move() })
    }

    private fun DataOutputStream.look(l: Look) {
        writeBoolean(l is Board)
        if (l is Board) board(l) else view(l as TableView)
    }

    private fun DataInputStream.look(): Look = if (readBoolean()) board() else view()

    private fun DataOutputStream.act(a: Act) {
        writeBoolean(a is Flow)
        if (a is Flow) {
            writeByte(a.note)
            writeByte(a.seat)
            writeShort(a.arg)
            writeByte(a.shifts.size)
            for (s in a.shifts) {
                writeByte(s.card)
                writeByte(s.from)
                writeByte(s.to)
                writeByte(s.slot)
                writeByte(s.layer)
            }
        } else {
            a as Ev
            writeByte(a.type)
            writeByte(a.player)
            writeLong(a.cards)
            writeByte(a.count)
            writeByte(a.card)
        }
    }

    private fun DataInputStream.act(): Act = if (readBoolean()) {
        val note = readUnsignedByte()
        val seat = readUnsignedByte()
        val arg = readShort().toInt()
        if (seat > 3) throw IOException("seat")
        Flow(List(readUnsignedByte()) { Shift(readByte().toInt(), readUnsignedByte(), readUnsignedByte(), readUnsignedByte(), readUnsignedByte()) }, note, seat, arg)
    } else Ev(readUnsignedByte(), readUnsignedByte(), readLong(), readUnsignedByte(), readByte().toInt())

    private fun DataOutputStream.view(v: TableView) {
        writeByte(v.n)
        writeBoolean(v.teams)
        writeByte(v.handSize)
        writeLong(v.hand)
        for (i in 0 until v.n) {
            writeByte(v.counts[i])
            writeLong(v.played[i])
            writeByte(v.playedCount[i])
            writeBoolean(v.up[i])
            writeByte(v.piles[i])
        }
        writeBoolean(v.trickActive)
        for (x in intArrayOf(v.leader, v.turn, v.best, v.k, v.winner, v.trump, v.openCard, v.stockLeft, v.hiddenCard, v.hiddenTo, v.maxLead, v.buraPlayer)) writeByte(x)
        writeLong(v.bestMask)
        writeShort(v.trickNo)
        writeBoolean(v.over)
    }

    private fun DataInputStream.view(): TableView {
        val n = readUnsignedByte()
        if (n !in 2..4) throw IOException("$n players")
        val teams = readBoolean()
        val size = readUnsignedByte()
        val hand = readLong()
        val counts = IntArray(n)
        val played = LongArray(n)
        val playedCount = IntArray(n)
        val up = BooleanArray(n)
        val piles = IntArray(n)
        for (i in 0 until n) {
            counts[i] = readUnsignedByte()
            played[i] = readLong()
            playedCount[i] = readUnsignedByte()
            up[i] = readBoolean()
            piles[i] = readUnsignedByte()
        }
        val active = readBoolean()
        val x = IntArray(12) { readByte().toInt() }
        val bestMask = readLong()
        val trickNo = readUnsignedShort()
        val over = readBoolean()
        return TableView(
            n = n, teams = teams, handSize = size, hand = hand, counts = counts.toList(), played = played.toList(), playedCount = playedCount.toList(),
            up = up.toList(), trickActive = active, leader = x[0], turn = x[1], best = x[2], bestMask = bestMask, k = x[3], winner = x[4],
            trickNo = trickNo, over = over, trump = x[5], openCard = x[6], stockLeft = x[7], hiddenCard = x[8], hiddenTo = x[9],
            piles = piles.toList(), maxLead = x[10], buraPlayer = x[11],
        )
    }

    fun write(m: HostMsg): ByteArray = write {
        writeLong(m.hostId)
        writeBoolean(m.left)
        writeBoolean(m.busy)
        writeInt(m.stateId)
        writeInt(m.ackMove)
        rules(m.rules)
        writeByte(m.seat)
        writeByte(m.players.size)
        for (p in m.players) player(p)
        writeInt(m.game)
        writeInt(m.round)
        writeByte(m.phase.ordinal)
        bytes(m.commit)
        writeBoolean(m.view != null)
        m.view?.let { look(it) }
        writeShort(m.moveIndex)
        writeByte(m.events.size)
        for (e in m.events) {
            writeInt(e.id)
            act(e.act)
        }
        ints(m.totals)
        ints(m.goats)
        writeBoolean(m.result != null)
        m.result?.let { r ->
            ints(r.points)
            ints(r.penalties)
            writeByte(r.bura)
            bytes(r.hostSeed)
            writeByte(r.seeds.size)
            for (s in r.seeds) bytes(s)
            writeByte(r.firstLeader)
            writeShort(r.moves.size)
            for (x in r.moves) move(x)
        }
    }

    fun readHost(b: ByteArray): HostMsg = read(b) {
        val m = HostMsg(
            hostId = readLong(), left = readBoolean(), busy = readBoolean(), stateId = readInt(), ackMove = readInt(), rules = rules(), seat = readUnsignedByte(),
            players = List(readUnsignedByte()) { player() }, game = readInt(), round = readInt(),
            phase = Phase.entries.getOrNull(readUnsignedByte()) ?: throw IOException("phase"),
            commit = bytes(),
            view = if (readBoolean()) look() else null,
            moveIndex = readUnsignedShort(),
            events = List(readUnsignedByte()) {
                NumberedEv(readInt(), act())
            },
            totals = ints(), goats = ints(),
            result = if (readBoolean()) WireResult(ints(), ints(), readByte().toInt(), bytes(), List(readUnsignedByte()) { bytes() }, readUnsignedByte(), List(readUnsignedShort()) { move() }) else null,
        )
        val n = m.players.size
        if (!m.busy && (n !in 2..4 || m.seat !in 1 until n || m.view != null && m.view.n != n)) throw IOException("table")
        m
    }

    fun write(m: GuestMsg): ByteArray = write {
        writeUTF(cleanName(m.name))
        writeBoolean(m.away)
        writeBoolean(m.left)
        writeInt(m.lastState)
        writeInt(m.seedGame)
        writeInt(m.seedRound)
        bytes(m.seed)
        writeInt(m.readyKey)
        writeBoolean(m.move != null)
        m.move?.let {
            writeInt(it.id)
            writeInt(it.game)
            writeInt(it.round)
            writeShort(it.index)
            move(it.move)
        }
        writeInt(m.reactId)
        writeByte(m.react)
    }

    fun readGuest(b: ByteArray): GuestMsg = read(b) {
        GuestMsg(
            name = cleanName(readUTF()), away = readBoolean(), left = readBoolean(), lastState = readInt(),
            seedGame = readInt(), seedRound = readInt(), seed = bytes(), readyKey = readInt(),
            move = if (readBoolean()) WireMove(readInt(), readInt(), readInt(), readUnsignedShort(), move()) else null,
            reactId = readInt(), react = readUnsignedByte(),
        )
    }
}
