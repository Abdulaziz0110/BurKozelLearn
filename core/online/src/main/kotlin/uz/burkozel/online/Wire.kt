package uz.burkozel.online

import uz.burkozel.engine.Ev
import uz.burkozel.engine.Move
import uz.burkozel.engine.TableView
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException

/** An event with its number in the whole session. */
data class NumberedEv(val id: Int, val ev: Ev)

internal enum class Phase { SEED, PLAY, ROUND_END, GAME_END }

/** Points and penalties of a finished round; index 0 is the player who reads it. */
internal class WireResult(
    val points: IntArray,
    val penalties: IntArray,
    val bura: Int,
    val hostSeed: ByteArray,
    val guestSeed: ByteArray,
    val firstLeader: Int,
    val moves: List<Move>,
)

/** All that the host tells, always complete: a lost or repeated message changes nothing. */
internal class HostMsg(
    val hostId: Long,
    val guestId: Long,
    val name: String,
    val away: Boolean,
    val left: Boolean,
    val busy: Boolean,
    val stateId: Int,
    val ackMove: Int,
    val game: Int,
    val round: Int,
    val phase: Phase,
    val commit: ByteArray,
    val view: TableView?,
    val moveIndex: Int,
    val events: List<NumberedEv>,
    val totals: IntArray,
    val wins: IntArray,
    val result: WireResult?,
    val hostReady: Boolean,
    val guestReady: Boolean,
    val reactId: Int,
    val react: Int,
)

internal class GuestMsg(
    val guestId: Long,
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

internal class OldVersion(val theirs: Int) : IOException("version $theirs")

/** Compact binary form of the messages. The first byte is the version of the language. */
internal object Wire {
    const val VERSION = 1
    private const val MAX_NAME = 24

    fun key(game: Int, round: Int) = game * 1000 + round

    private inline fun write(f: DataOutputStream.() -> Unit): ByteArray {
        val b = ByteArrayOutputStream(512)
        val o = DataOutputStream(b)
        o.writeByte(VERSION)
        o.f()
        return b.toByteArray()
    }

    private inline fun <T> read(b: ByteArray, f: DataInputStream.() -> T): T {
        val i = DataInputStream(ByteArrayInputStream(b))
        val v = i.readUnsignedByte()
        if (v != VERSION) throw OldVersion(v)
        return i.f()
    }

    fun cleanName(s: String): String = s.filter { !it.isISOControl() }.trim().take(MAX_NAME)

    fun DataOutputStream.bytes(b: ByteArray) {
        writeByte(b.size)
        write(b)
    }

    fun DataInputStream.bytes(): ByteArray = ByteArray(readUnsignedByte()).also { readFully(it) }

    fun DataOutputStream.move(m: Move) {
        writeByte(m.type)
        writeLong(m.mask)
    }

    fun DataInputStream.move(): Move {
        val t = readUnsignedByte()
        if (t > Move.BURA) throw IOException("move $t")
        return Move(t, readLong())
    }

    private fun DataOutputStream.ints(a: IntArray) {
        writeByte(a.size)
        for (x in a) writeInt(x)
    }

    private fun DataInputStream.ints(): IntArray = IntArray(readUnsignedByte()) { readInt() }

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
        writeLong(m.guestId)
        writeUTF(cleanName(m.name))
        writeBoolean(m.away)
        writeBoolean(m.left)
        writeBoolean(m.busy)
        writeInt(m.stateId)
        writeInt(m.ackMove)
        writeInt(m.game)
        writeInt(m.round)
        writeByte(m.phase.ordinal)
        bytes(m.commit)
        writeBoolean(m.view != null)
        m.view?.let { view(it) }
        writeShort(m.moveIndex)
        writeByte(m.events.size)
        for (e in m.events) {
            writeInt(e.id)
            writeByte(e.ev.type)
            writeByte(e.ev.player)
            writeLong(e.ev.cards)
            writeByte(e.ev.count)
            writeByte(e.ev.card)
        }
        ints(m.totals)
        ints(m.wins)
        writeBoolean(m.result != null)
        m.result?.let { r ->
            ints(r.points)
            ints(r.penalties)
            writeByte(r.bura)
            bytes(r.hostSeed)
            bytes(r.guestSeed)
            writeByte(r.firstLeader)
            writeShort(r.moves.size)
            for (x in r.moves) move(x)
        }
        writeBoolean(m.hostReady)
        writeBoolean(m.guestReady)
        writeInt(m.reactId)
        writeByte(m.react)
    }

    fun readHost(b: ByteArray): HostMsg = read(b) {
        HostMsg(
            hostId = readLong(), guestId = readLong(), name = cleanName(readUTF()), away = readBoolean(), left = readBoolean(), busy = readBoolean(),
            stateId = readInt(), ackMove = readInt(), game = readInt(), round = readInt(),
            phase = Phase.entries.getOrNull(readUnsignedByte()) ?: throw IOException("phase"),
            commit = bytes(),
            view = if (readBoolean()) view() else null,
            moveIndex = readUnsignedShort(),
            events = List(readUnsignedByte()) {
                NumberedEv(readInt(), Ev(readUnsignedByte(), readUnsignedByte(), readLong(), readUnsignedByte(), readByte().toInt()))
            },
            totals = ints(), wins = ints(),
            result = if (readBoolean()) WireResult(ints(), ints(), readByte().toInt(), bytes(), bytes(), readUnsignedByte(), List(readUnsignedShort()) { move() }) else null,
            hostReady = readBoolean(), guestReady = readBoolean(), reactId = readInt(), react = readUnsignedByte(),
        )
    }

    fun write(m: GuestMsg): ByteArray = write {
        writeLong(m.guestId)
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
            guestId = readLong(), name = cleanName(readUTF()), away = readBoolean(), left = readBoolean(), lastState = readInt(),
            seedGame = readInt(), seedRound = readInt(), seed = bytes(), readyKey = readInt(),
            move = if (readBoolean()) WireMove(readInt(), readInt(), readInt(), readUnsignedShort(), move()) else null,
            reactId = readInt(), react = readUnsignedByte(),
        )
    }
}
