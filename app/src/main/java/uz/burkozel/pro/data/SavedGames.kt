package uz.burkozel.pro.data

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import uz.burkozel.engine.Move
import uz.burkozel.engine.SessionStats
import uz.burkozel.pro.ui.game.MistakeUi
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.IOException

/** A table with bots that has been left: the deck and the moves of the round bring it back exactly. */
class SavedGame(
    val players: Int,
    val teams: Boolean,
    val botLevel: Int,
    val round: Int,
    /** Seat of the first move in this round. */
    val first: Int,
    /** Penalties and the record as they were before the end of this round. */
    val totals: List<Int>,
    val stats: SessionStats,
    val mistakes: List<MistakeUi>,
    val userTurns: Int,
    val deck: IntArray,
    val moves: List<Move>,
)

/** Unfinished games with bots: the free one and one for every step of the course. */
class SavedGames(internal val folder: File, private val scope: CoroutineScope) {
    /** One after another, in the order of the calls. */
    @OptIn(ExperimentalCoroutinesApi::class)
    private val disk = Dispatchers.IO.limitedParallelism(1)
    private val flow = MutableStateFlow<Map<String, SavedGame>>(emptyMap())

    /** By the step; the free game is [FREE]. */
    val all: StateFlow<Map<String, SavedGame>> = flow

    init {
        scope.launch {
            val found = withContext(disk) {
                folder.listFiles().orEmpty().filter { it.name.startsWith(HEAD) && it.name.endsWith(TAIL) }
                    .mapNotNull { f -> read(f)?.let { f.name.removePrefix(HEAD).removeSuffix(TAIL) to it } }
            }
            flow.update { found.toMap() + it }
        }
    }

    suspend fun load(id: String): SavedGame? = withContext(disk) { read(file(id)) }

    fun save(id: String, g: SavedGame) {
        flow.update { it + (id to g) }
        scope.launch(disk) { write(file(id), g) }
    }

    fun drop(id: String) {
        flow.update { it - id }
        scope.launch(disk) { file(id).delete() }
    }

    private fun file(id: String) = File(folder, HEAD + id + TAIL)

    private fun write(f: File, g: SavedGame) {
        val b = ByteArrayOutputStream()
        DataOutputStream(b).run {
            writeByte(VERSION)
            writeByte(g.players)
            writeBoolean(g.teams)
            writeByte(g.botLevel)
            writeInt(g.round)
            writeByte(g.first)
            writeInt(g.userTurns)
            for (i in 0 until 4) writeInt(g.totals.getOrElse(i) { 0 })
            val s = g.stats
            for (x in intArrayOf(s.decisions, s.mistakes, s.quizCorrect, s.quizTotal, s.rounds, s.myPenalty, s.oppPenalty)) writeInt(x)
            writeDouble(s.lossSum)
            writeShort(g.mistakes.size)
            for (m in g.mistakes) {
                writeInt(m.roundNo)
                move(m.mine)
                move(m.best)
                writeDouble(m.loss)
            }
            for (c in g.deck) writeByte(c)
            writeShort(g.moves.size)
            for (m in g.moves) move(m)
        }
        try {
            val t = File(f.path + ".new")
            t.writeBytes(b.toByteArray())
            t.renameTo(f)
        } catch (e: IOException) {
            // no room: the game only can not be continued after it has been left
        }
    }

    private fun read(f: File): SavedGame? = try {
        if (!f.isFile) null else DataInputStream(f.readBytes().inputStream()).run {
            require(readUnsignedByte() == VERSION)
            val players = readUnsignedByte()
            val teams = readBoolean()
            val level = readUnsignedByte()
            val round = readInt()
            val first = readUnsignedByte()
            val turns = readInt()
            val totals = List(4) { readInt() }
            val s = SessionStats()
            s.decisions = readInt()
            s.mistakes = readInt()
            s.quizCorrect = readInt()
            s.quizTotal = readInt()
            s.rounds = readInt()
            s.myPenalty = readInt()
            s.oppPenalty = readInt()
            s.lossSum = readDouble()
            val mistakes = List(readUnsignedShort()) { MistakeUi(readInt(), move(), move(), readDouble()) }
            val deck = IntArray(36) { readUnsignedByte() }
            val moves = List(readUnsignedShort()) { move() }
            require(players in 2..4 && deck.sorted() == (0 until 36).toList())
            SavedGame(players, teams, level, round, first, totals, s, mistakes, turns, deck, moves)
        }
    } catch (e: IOException) {
        null
    } catch (e: IllegalArgumentException) {
        null
    }

    private fun DataOutputStream.move(m: Move) {
        writeByte(m.type)
        writeLong(m.mask)
    }

    private fun DataInputStream.move() = Move(readUnsignedByte(), readLong())

    companion object {
        const val FREE = "free"
        private const val VERSION = 1
        private const val HEAD = "game-"
        private const val TAIL = ".bin"
    }
}
