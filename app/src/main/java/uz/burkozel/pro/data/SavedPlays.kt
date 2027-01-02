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
import uz.burkozel.games.Kind
import uz.burkozel.games.Rules
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.IOException

/** A table of one of the common games that has been left: the deck and the moves bring it back exactly. */
class SavedPlay(
    val rules: Rules, val level: Int, val round: Int, val first: Int, val totals: List<Int>, val decisions: Int, val mistakes: Int, val deck: IntArray, val moves: List<Move>,
)

/** One unfinished game with bots for every kind. */
class SavedPlays(private val folder: File, private val scope: CoroutineScope) {
    @OptIn(ExperimentalCoroutinesApi::class)
    private val disk = Dispatchers.IO.limitedParallelism(1)
    private val flow = MutableStateFlow<Map<String, SavedPlay>>(emptyMap())
    val all: StateFlow<Map<String, SavedPlay>> = flow

    init {
        scope.launch {
            val found = withContext(disk) { Kind.entries.mapNotNull { k -> read(file(k.name))?.let { k.name to it } } }
            flow.update { found.toMap() + it }
        }
    }

    suspend fun load(id: String): SavedPlay? = withContext(disk) { read(file(id)) }

    fun save(id: String, g: SavedPlay) {
        flow.update { it + (id to g) }
        scope.launch(disk) { write(file(id), g) }
    }

    fun drop(id: String) {
        flow.update { it - id }
        scope.launch(disk) { file(id).delete() }
    }

    private fun file(id: String) = File(folder, "play-$id.bin")

    private fun write(f: File, g: SavedPlay) {
        val b = ByteArrayOutputStream()
        DataOutputStream(b).run {
            writeByte(VERSION)
            writeUTF(g.rules.kind.name)
            writeByte(g.rules.n)
            writeBoolean(g.rules.teams)
            writeByte(g.rules.variant)
            for (x in intArrayOf(g.level, g.round, g.first, g.decisions, g.mistakes)) writeInt(x)
            for (i in 0 until 4) writeInt(g.totals.getOrElse(i) { 0 })
            writeByte(g.deck.size)
            for (c in g.deck) writeByte(c)
            writeShort(g.moves.size)
            for (m in g.moves) {
                writeByte(m.type)
                writeLong(m.mask)
                writeByte(m.arg)
            }
        }
        try {
            val t = File(f.path + ".new")
            t.writeBytes(b.toByteArray())
            t.renameTo(f)
        } catch (e: IOException) {
            // no room: the game only can not be continued after it has been left
        }
    }

    private fun read(f: File): SavedPlay? = try {
        if (!f.isFile) null else DataInputStream(f.readBytes().inputStream()).run {
            require(readUnsignedByte() == VERSION)
            val rules = Rules(Kind.valueOf(readUTF()), readUnsignedByte(), readBoolean(), readUnsignedByte())
            val x = IntArray(5) { readInt() }
            val totals = List(4) { readInt() }
            val deck = IntArray(readUnsignedByte()) { readUnsignedByte() }
            require(rules.n in 2..4 && deck.sorted() == (0 until rules.pack).toList())
            SavedPlay(rules, x[0], x[1], x[2], totals, x[3], x[4], deck, List(readUnsignedShort()) { Move(readUnsignedByte(), readLong(), readUnsignedByte()) })
        }
    } catch (e: IOException) {
        null
    } catch (e: IllegalArgumentException) {
        null
    }

    private companion object {
        const val VERSION = 1
    }
}
