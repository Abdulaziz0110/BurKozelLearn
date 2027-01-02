package uz.burkozel.pro

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import uz.burkozel.online.NumberedEv
import uz.burkozel.pro.ui.look.BurkozelTheme
import uz.burkozel.pro.ui.look.CardArt
import uz.burkozel.pro.ui.look.LocalCardArt
import uz.burkozel.pro.ui.parts.rememberLabels
import uz.burkozel.pro.ui.table.Seat
import java.util.Random
import org.junit.Assert.assertEquals
import uz.burkozel.games.Act
import uz.burkozel.games.Board
import uz.burkozel.games.Kind
import uz.burkozel.games.Pack
import uz.burkozel.games.Pirra
import uz.burkozel.games.Plain
import uz.burkozel.games.Rules
import uz.burkozel.pro.ui.board.BoardController
import uz.burkozel.pro.ui.board.BoardFeed
import uz.burkozel.pro.ui.board.BoardScene

/** The moving table of the new games never has to correct itself either. */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "w393dp-h700dp-xhdpi")
class BoardMovementTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()
    private var feed by mutableStateOf<BoardFeed?>(null)
    private val table = BoardController()
    private val events = ArrayList<NumberedEv>()
    private var next = 0

    private fun tell(d: Plain, list: List<Act>) {
        for (e in list) events.add(NumberedEv(next++, e))
        while (events.size > 40) events.removeAt(0)
        feed = BoardFeed(1, d.look(0) as Board, ArrayList(events))
    }

    private fun settle(d: Plain, r: Rules) {
        var n = 0
        do {
            rule.mainClock.advanceTimeBy(100)
            rule.runOnIdle {}
            assertTrue("$r harakat tugamadi", n++ < 400)
        } while (!table.idle || table.busy)
        val b = d.look(0) as Board
        assertEquals("$r tuzatish kerak bo'lmasin", 0, table.corrections)
        assertEquals("$r", b.hand, table.nodes.filter { it.inHand }.fold(0L) { a, x -> a or Pack.bit(x.face) })
        assertEquals("$r", b.counts, table.counts.take(b.n))
        assertEquals("$r ortiqcha karta", Pack.count(b.hand) + b.table.size + (if (b.open >= 0) 1 else 0), table.nodes.size)
        assertEquals(null, table.word)
        // nothing that is hidden has a face on the table
        for (x in table.nodes) if (!x.inHand && x.face >= 0) assertTrue("$r yashirin karta ko'rindi", x.face == b.open || b.table.any { it.card == x.face })
    }

    private fun whole(r: Rules, seeds: IntRange) {
        val art = CardArt(rule.activity)
        rule.setContent {
            CompositionLocalProvider(LocalCardArt provides art) { BurkozelTheme(false) { BoardScene(feed, table, rememberLabels(r.n), List(r.n) { Seat("Bot $it") }, Modifier.fillMaxSize()) } }
        }
        for (seed in seeds) {
            val rnd = Random(seed.toLong())
            val d = r.deal(IntArray(r.pack) { it }.also { Plain.shuffle(it, rnd) }, seed % r.n) as Plain
            tell(d, d.opening()[0])
            settle(d, r)
            while (!d.over) {
                val list = d.moves()
                tell(d, d.play(if (rnd.nextInt(4) == 0) list[rnd.nextInt(list.size)] else d.copy().quick(rnd))[0])
                settle(d, r)
            }
        }
    }

    @Test
    fun durak() = whole(Rules(Kind.DURAK, 3, variant = 1), 1..5)

    @Test
    fun o108() = whole(Rules(Kind.O108, 2), 1..6)

    @Test
    fun pirra() = whole(Rules(Kind.PIRRA, 2, variant = Pirra.CLEAN), 1..4)

    @Test
    fun ishon() = whole(Rules(Kind.ISHON, 3), 1..4)

    @Test
    fun nine() = whole(Rules(Kind.NINE, 4), 1..4)
}
