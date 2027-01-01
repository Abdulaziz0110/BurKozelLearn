package uz.burkozel.online

import uz.burkozel.engine.Cards
import uz.burkozel.engine.Game
import uz.burkozel.engine.Move
import uz.burkozel.engine.TableView
import kotlin.system.exitProcess

/** A legal answer without much thinking. */
internal fun anyMove(v: TableView): Move {
    if (v.canBura()) return Move(Move.BURA, 0)
    val h = Cards.list(v.hand).sortedBy { Cards.points(it) }
    if (!v.trickActive) return Move(Move.LEAD, Cards.bit(h[0]))
    for (sub in 1 until (1 shl h.size)) {
        var m = 0L
        for (i in h.indices) if (sub and (1 shl i) != 0) m = m or Cards.bit(h[i])
        if (v.canAnswer(m, true)) return Move(Move.UP, m)
    }
    return Move(Move.DOWN, h.take(v.k).fold(0L) { a, c -> a or Cards.bit(c) })
}

/**
 * A friend on a computer for a phone under test: `java -jar friend.jar join CODE NAME ROUNDS` or `java -jar friend.jar host NAME SIZE ROUNDS`.
 * Plays through the public servers, prints what happens and leaves after the given number of rounds.
 */
fun main(args: Array<String>) {
    val host = args[0] == "host"
    val name = args[if (host) 1 else 2]
    val rounds = args[3].toInt()
    var said = ""
    val changed = { s: OnlineState ->
        val line = "${s.stage} ${s.game}/${s.round} " + s.players.joinToString(",") { "${it.name}:${it.kind}${if (it.online) "" else ":uzilgan"}" }
        if (line != said) println(line)
        said = line
    }
    val s = if (host) HostSession(Room(Room.newCode()), name, args[2].toInt(), false, changed) else GuestSession(Room(args[1]), name, changed)
    if (host) println("KOD ${s.room.code}")
    val c = OnlineClient(s, think = { Game.chooseBotMove(it, 0, 1) })
    c.start()
    val end = System.currentTimeMillis() + 15 * 60_000
    var done = 0
    var seen = ""
    while (System.currentTimeMillis() < end && s.state.stage != Stage.LEFT) {
        Thread.sleep(250)
        val o = s.state
        val v = o.view
        when (o.stage) {
            Stage.PLAYING -> if (v != null && v.myTurn && !o.sending) s.play(anyMove(v))
            Stage.ROUND_END, Stage.GAME_END -> if (!o.meReady) {
                if (seen != "${o.game}/${o.round}") {
                    seen = "${o.game}/${o.round}"
                    done++
                    println("RAUND $done ochko ${o.result?.points} halol ${o.result?.fair}")
                }
                if (done >= rounds) break
                s.ready()
            }
            else -> Unit
        }
    }
    println("KETDI ${s.state.stage}\n${c.describe()}")
    c.leave()
    Thread.sleep(3000)
    exitProcess(0)
}
