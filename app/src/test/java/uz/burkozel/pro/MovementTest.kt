package uz.burkozel.pro

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import uz.burkozel.engine.Ai
import uz.burkozel.engine.Cards
import uz.burkozel.engine.Events
import uz.burkozel.engine.Move
import uz.burkozel.engine.Round
import uz.burkozel.engine.TableView
import uz.burkozel.online.NumberedEv
import uz.burkozel.pro.ui.look.BurkozelTheme
import uz.burkozel.pro.ui.look.CardArt
import uz.burkozel.pro.ui.look.LocalCardArt
import uz.burkozel.pro.ui.parts.rememberLabels
import uz.burkozel.pro.ui.table.Banner
import uz.burkozel.pro.ui.table.Seat
import uz.burkozel.pro.ui.table.TableController
import uz.burkozel.pro.ui.table.TableFeed
import uz.burkozel.pro.ui.table.TableScene
import java.io.File
import java.util.Random

/** The moving table: after every movement it must show exactly the true position, without having to correct itself. */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "w393dp-h700dp-xhdpi")
class MovementTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private var feed by mutableStateOf<TableFeed?>(null)
    private val table = TableController()
    private val events = ArrayList<NumberedEv>()
    private var next = 0

    private fun show(n: Int) {
        val art = CardArt(rule.activity)
        rule.setContent {
            CompositionLocalProvider(LocalCardArt provides art) {
                BurkozelTheme(false) { TableScene(feed, table, rememberLabels(n), List(n) { Seat(if (it == 0) "Siz" else "Bot $it", turn = feed?.view?.turn == it) }, Modifier.fillMaxSize()) }
            }
        }
    }

    private fun tell(r: Round, list: List<uz.burkozel.engine.Ev>) {
        for (e in list) events.add(NumberedEv(next++, e))
        while (events.size > 40) events.removeAt(0)
        feed = TableFeed(1, TableView.of(r, 0), ArrayList(events))
    }

    private fun frame(name: String) {
        val v = rule.activity.window.decorView
        val b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
        rule.runOnUiThread { v.draw(Canvas(b)) }
        val dir = File("build/screens/move").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    /** Lets the movement finish and compares the table with the truth. */
    private fun settle(r: Round) {
        var n = 0
        do {
            rule.mainClock.advanceTimeBy(100)
            rule.runOnIdle {}
            assertTrue("harakat tugamadi: idle=${table.idle} told=${table.told} next=$next banner=${table.banner}", n++ < 300)
        } while (!table.idle || table.told != next - 1 || table.busy)
        val v = TableView.of(r, 0)
        assertEquals("tuzatish kerak bo'lmasin", 0, table.corrections)
        assertEquals(v.hand, table.nodes.filter { it.inHand }.fold(0L) { a, n -> a or Cards.bit(n.face) })
        assertEquals(v.piles, table.piles.take(v.n))
        assertEquals(v.trump, table.trump)
        assertEquals(null, table.banner)
        // what the player may not see is not on the table either
        for (n in table.nodes) if (n.flip.value < 0.5f && !n.inHand && v.playedCount.sum() == 0) assertTrue(n.face == -1 || Cards.has(v.hand, n.face) || n.face == v.openCard || n.face == v.hiddenCard)
    }

    private fun whole(n: Int, teams: Boolean, seeds: IntRange) {
        show(n)
        for (seed in seeds) {
            val rnd = Random(seed.toLong())
            val r = Round()
            r.deal(rnd, n, teams, seed % n)
            tell(r, listOf(Events.deal(r, 0)))
            settle(r)
            val ai = Ai(Random(seed.toLong()))
            while (!r.over) {
                val m = when {
                    Ai.isLegal(r, r.turn, Move(Move.BURA, 0)) && rnd.nextInt(4) == 0 -> Move(Move.BURA, 0)
                    Ai.isLegal(r, r.turn, Move(Move.SWAP, 0)) -> Move(Move.SWAP, 0)
                    else -> ai.heuristic(r, r.turn)
                }
                tell(r, Events.apply(r, m)[0])
                settle(r)
            }
        }
    }

    @Test
    fun twoPlayers() = whole(2, false, 1..12)

    @Test
    fun threePlayers() = whole(3, false, 1..6)

    @Test
    fun fourPlayers() = whole(4, true, 1..6)

    /** Pictures of the movements, to look at them. */
    @Test
    fun pictures() {
        rule.mainClock.autoAdvance = false
        show(2)
        fun film(name: String, times: List<Int>) {
            var at = 0
            for (t in times) {
                rule.mainClock.advanceTimeBy((t - at).toLong())
                at = t
                frame("$name-$t")
            }
        }
        val found = HashSet<String>()
        for (seed in 1..60) {
            val r = Round()
            r.deal(Random(seed.toLong()), 2, false, seed % 2)
            tell(r, listOf(Events.deal(r, 0)))
            if (found.add("deal")) film("1-deal", listOf(400, 700, 1000, 1400, 1700, 2100))
            settle(r)
            val ai = Ai(Random(seed.toLong()))
            while (!r.over) {
                val bura = Ai.isLegal(r, r.turn, Move(Move.BURA, 0))
                val swap = Ai.isLegal(r, r.turn, Move(Move.SWAP, 0))
                val m = if (bura) Move(Move.BURA, 0) else if (swap) Move(Move.SWAP, 0) else ai.heuristic(r, r.turn)
                val e = Events.apply(r, m)[0]
                tell(r, e)
                when {
                    bura && found.add("bura") -> film("5-bura", listOf(200, 500, 1500, 2200))
                    swap && found.add("swap") -> film("4-swap", listOf(200, 600, 1100, 1300))
                    e.any { it.type == uz.burkozel.engine.Ev.DRAW_LAST } && found.add("last") -> film("3-last", listOf(300, 1300, 1700, 2000, 2400, 3300, 3700, 4000))
                    e.size > 1 && r.trickNo == 2 && found.add("trick") -> film("2-trick", listOf(150, 300, 700, 1250, 1450, 1700, 1900))
                    else -> Unit
                }
                settle(r)
            }
            if (found.size == 5) break
        }
        assertEquals(setOf("deal", "trick", "last", "swap", "bura"), found)
        assertTrue(table.banner == null || table.banner is Banner)
    }
}
