package uz.burkozel.pro

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import uz.burkozel.engine.Cards
import uz.burkozel.pro.data.SettingsEntity

/** Plays with bots through the screen: every button of the table is pressed. */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "w393dp-h851dp-xhdpi")
class GameTest {
    @get:Rule
    val rule = createAndroidComposeRule<MainActivity>()

    private val p by lazy { Phone(rule) }
    private val names = listOf("pika", "chillak", "g'isht", "chervi")
    private val ranks = listOf("olti", "yetti", "sakkiz", "to'qqiz", "valet", "dama", "qirol", "o'n", "tuz")
    private fun speak(c: Int) = names[Cards.suit(c)] + " " + ranks[Cards.rank(c)]

    /** Cards of my hand that can be touched now. */
    private fun hand(): List<Int> = (0 until 36).filter { p.can(speak(it)) }

    private fun play(k: String, s: SettingsEntity, rounds: Int, shots: Boolean, untilKozel: Boolean = false) {
        runBlocking { p.app.repo.saveSettings(s) }
        p.app.prefs.change { it.copy(speed = 2) }
        p.tap("O'ynash")
        if (shots) {
            p.pass(700)
            p.save("$k-1-deal")
        }
        var turns = 0
        var done = 0
        val taken = HashSet<String>()
        fun once(name: String) {
            if (shots && taken.add(name)) p.save("$k-$name")
        }
        while (done < rounds) {
            p.until(60_000, "navbat") { hand().isNotEmpty() || p.can("Keyingi raund") || p.can("Yana o'ynash") || p.seen("Nechta") || p.can("Bosh sahifa") }
            if (p.can("Keyingi raund") || p.can("Yana o'ynash")) {
                done++
                p.pass(2600)
                once("7-end")
                if (p.can("Qarorlarim")) {
                    p.tap("Qarorlarim")
                    p.pass(500)
                    once("8-details")
                }
                if (untilKozel && p.can("Yana o'ynash")) break
                if (done < rounds) p.tap(if (p.can("Keyingi raund")) "Keyingi raund" else "Yana o'ynash")
                continue
            }
            val h = hand()
            if (h.isEmpty()) continue
            turns++
            if (turns == 1) once("2-hand")
            if (s.hints && turns == 2) {
                p.press("Maslahat")
                p.until(20_000, "maslahat") { p.seen("sinov") }
                p.pass(500)
                once("3-hint")
                p.press("Hisob")
                p.pass(500)
                once("4-count")
                p.tap("Yopish")
                p.pass(400)
            }
            if (p.can("BURA!")) {
                p.tap("BURA!")
                p.pass(700)
                once("6-bura")
                continue
            }
            if (p.can("Tuzni olish")) {
                p.tap("Tuzni olish")
                p.pass(500)
                once("6-swap")
                continue
            }
            // the first legal answer that the buttons accept
            val lead = !p.seen("Bosish")
            if (lead) {
                p.press(speak(h.minByOrNull { Cards.points(it) } ?: h[0]))
                p.pass(300)
                once("5-lead")
                p.tap("Yurish")
            } else {
                var played = false
                for (c in h) {
                    p.press(speak(c))
                    if (p.can("Bosish")) {
                        p.pass(300)
                        once("5-beat")
                        p.tap("Bosish")
                        played = true
                        break
                    }
                    if (p.can("Yopiq tashlash") && c == h.last()) {
                        p.tap("Yopiq tashlash")
                        played = true
                        break
                    }
                    if (!p.can("Yopiq tashlash")) continue
                    p.press(speak(c))
                }
                if (!played) {
                    // several cards are needed: throw the cheapest ones
                    for (c in h) if (!p.can("Yopiq tashlash")) p.press(speak(c))
                    p.tap("Yopiq tashlash")
                }
            }
            p.pass(260)
            if (turns == 1) once("6-moving")
            assertTrue(turns < 200)
        }
        if (p.can("Bosh sahifa")) p.tap("Bosh sahifa") else p.back()
        p.until(what = "bosh sahifa") { p.can("O'ynash") || p.can("Yangi o'yin") }
    }

    @Test
    fun twoWithHelp() = play("g2", SettingsEntity(players = 2, botLevel = 0, quizRate = 0), 1, true)

    @Test
    fun twoUntilKozel() {
        play("k2", SettingsEntity(players = 2, botLevel = 0, showScore = false, showTracker = false, hints = false, feedback = false, quizRate = 0), 20, true, untilKozel = true)
        assertTrue(runBlocking { p.app.repo.recentGames.first() }.isNotEmpty())
    }

    @Test
    fun three() = play("g3", SettingsEntity(players = 3, botLevel = 0, hints = false, feedback = false, quizRate = 0), 1, true)

    @Test
    fun teams() = play("g4", SettingsEntity(players = 4, teams = true, botLevel = 0, hints = false, feedback = false, quizRate = 0), 1, true)
}
