package uz.burkozel.pro

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import uz.burkozel.pro.data.SavedGames
import uz.burkozel.pro.data.SettingsEntity

/** A game with bots is never lost: it waits with the same cards and the same score. */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "w393dp-h851dp-xhdpi")
class ResumeTest {
    @get:Rule
    val rule = createAndroidComposeRule<MainActivity>()
    private val p by lazy { Phone(rule) }

    private val saved get() = p.app.games.all.value[SavedGames.FREE]

    /** My move, whatever it is: the first card that a button accepts. */
    private fun move() {
        p.until(60_000, "navbat") { p.cards().isNotEmpty() }
        val h = p.cards()
        for (c in h) {
            p.press(c)
            for (b in listOf("Yurish", "Bosish")) if (p.can(b)) {
                p.tap(b)
                p.pass(300)
                return
            }
            p.press(c)
        }
        for (c in h) if (!p.can("Yopiq tashlash")) p.press(c)
        p.tap("Yopiq tashlash")
        p.pass(300)
    }

    private fun start(s: SettingsEntity) {
        runBlocking { p.app.repo.saveSettings(s) }
        p.app.prefs.change { it.copy(speed = 2) }
        p.tap("O'ynash")
    }

    @Test
    fun goesOnWithTheSameCards() {
        start(SettingsEntity(players = 3, botLevel = 0, hints = false, feedback = false, quizRate = 0))
        p.until(60_000, "birinchi navbat") { p.cards().isNotEmpty() }
        assertNull("hali yurish yo'q", saved)
        move()
        p.until(60_000, "ikkinchi navbat") { p.cards().isNotEmpty() }
        val hand = p.cards().toSet()
        val moves = saved?.moves?.size ?: 0
        assertTrue("$moves", moves >= 3)
        // leaving asks nothing
        p.back()
        p.until(what = "bosh sahifa") { p.can("Davom ettirish") }
        assertTrue(p.seen("Tugamagan o'yin: 3 kishi, 1-raund"))
        p.pass(400)
        p.save("r-1-home")
        // another choice for a new game changes nothing in the old one
        p.app.scope.run { runBlocking { p.app.repo.saveSettings(SettingsEntity(players = 2, botLevel = 2, hints = false, feedback = false, quizRate = 0)) } }
        p.tap("Davom ettirish")
        p.until(60_000, "o'sha qo'l") { p.cards().isNotEmpty() }
        assertEquals(hand, p.cards().toSet())
        assertEquals(3, saved?.players)
        // the process is killed: everything is read from the file
        rule.activityRule.scenario.recreate()
        p.until(60_000, "qayta ochildi") { p.cards().isNotEmpty() }
        assertEquals(hand, p.cards().toSet())
        move()
        p.back()
        p.until(what = "bosh sahifa") { p.can("Yangi o'yin") }
        val again = runBlocking { SavedGames(p.app.games.folder, p.app.scope).load(SavedGames.FREE) }
        assertEquals(saved?.moves, again?.moves)
        p.tap("Yangi o'yin")
        p.until(60_000, "yangi o'yin") { p.cards().isNotEmpty() }
        assertNull(saved)
        assertFalse(p.cards().toSet() == hand)
    }

    /** A bad move may be taken back while the coach is showing the better one. */
    @Test
    fun mistakeIsTakenBack() {
        start(SettingsEntity(players = 2, botLevel = 0, hints = false, feedback = true, showScore = false, showTracker = false, quizRate = 0))
        var tries = 0
        while (true) {
            p.until(60_000, "navbat yoki yakun") { p.cards().isNotEmpty() || p.can("Keyingi raund") || p.can("Yana o'ynash") }
            if (p.can("Keyingi raund")) { p.tap("Keyingi raund"); continue }
            if (p.can("Yana o'ynash")) { p.tap("Yana o'ynash"); continue }
            val hand = p.cards().toSet()
            val before = saved?.moves?.size ?: 0
            // the most expensive card is usually a mistake
            val c = hand.maxByOrNull { n -> listOf("olti", "yetti", "sakkiz", "to'qqiz", "valet", "dama", "qirol", "o'n", "tuz").indexOfFirst { n.endsWith(" $it") } } ?: continue
            p.press(c)
            if (!p.can("Yurish") && !p.can("Yopiq tashlash")) { p.press(c); move(); continue }
            p.tap(if (p.can("Yurish")) "Yurish" else "Yopiq tashlash")
            p.pass(200)
            val until = System.currentTimeMillis() + 2500
            while (System.currentTimeMillis() < until && !p.can("Qaytarish")) { p.pass(50); Thread.sleep(20) }
            if (p.can("Qaytarish")) {
                p.pass(400)
                p.save("r-2-mistake")
                p.until(what = "stol tinchidi") { p.tap("Qaytarish"); !p.can("Qaytarish") }
                p.until(60_000, "qaytdi") { p.cards().isNotEmpty() }
                assertEquals(hand, p.cards().toSet())
                assertTrue((saved?.moves?.size ?: 0) <= before + 1)
                assertNotNull(saved)
                break
            }
            assertTrue("xato topilmadi", ++tries < 40)
        }
    }
}
