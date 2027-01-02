package uz.burkozel.pro

import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import androidx.compose.ui.semantics.getOrNull
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import uz.burkozel.games.Kind
import uz.burkozel.pro.data.GameChoice
import uz.burkozel.pro.data.SettingsEntity

/** Plays the five new games through the screen, with fingers on cards and buttons. */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "w393dp-h851dp-xhdpi")
class NewGamesTest {
    @get:Rule
    val rule = createAndroidComposeRule<MainActivity>()
    private val p by lazy { Phone(rule) }
    private val ends = listOf("Keyingi raund", "Yana o'ynash")
    private val main = listOf("Yurish", "Tashlash", "Urish", "Qo'yish", "Olish")
    private val other = listOf("Bo'ldi", "Olaman", "Karta olish", "O'tkazib yuborish", "Ishonaman", "Ishonmayman!")

    private var stuckNow = false
    private fun chosen() = rule.onAllNodes(androidx.compose.ui.test.isSelected()).fetchSemanticsNodes().mapNotNull { it.config.getOrNull(androidx.compose.ui.semantics.SemanticsProperties.ContentDescription)?.firstOrNull() }
    private fun over() = ends.any { p.can(it) }

    /** One move: a card the buttons accept, otherwise a button without a card. */
    private fun move(k: Kind, n: Int): Boolean {
        val cards = p.cards()
        if (k == Kind.ISHON && n % 4 == 3 && p.can("Ishonmayman!")) {
            p.tap("Ishonmayman!")
            return true
        }
        for (c in cards) {
            p.press(c)
            if (stuckNow) println("SINOV $c tanlangan=${chosen()} tugma=${main.filter { p.can(it) }}")
            val b = main.firstOrNull { p.can(it) }
            if (b != null) {
                p.tap(b)
                p.pass(300)
                if (p.seen("Qaysi rangni buyurasiz")) {
                    p.save("n-$k-rang")
                    p.press("chervi")
                }
                if (p.seen("Nima deysiz")) {
                    p.save("n-$k-nom")
                    p.tap(listOf("7", "8", "9", "10", "V", "D", "K", "T", "6").first { p.can(it) })
                }
                p.pass(200)
                return true
            }
            if (c in p.cards()) p.press(c)
        }
        val b = other.firstOrNull { p.can(it) } ?: return false
        p.tap(b)
        return true
    }

    private fun play(kind: Kind, name: String, table: Int, k: String, theme: Int = 1, variant: Int = 1) {
        runBlocking { p.app.repo.saveSettings(SettingsEntity(hints = true, feedback = true)) }
        p.app.prefs.change { it.copy(speed = 2, theme = theme, games = mapOf(kind.name to GameChoice(table, 0, variant))) }
        p.game(name)
        p.save("n-$k-0-page")
        p.tap("O'ynash")
        var n = 0
        var stuck = 0
        while (true) {
            p.until(60_000, "$kind navbat") { over() || p.can("Maslahat") }
            if (over()) break
            if (n == 1) {
                p.press("Maslahat")
                p.pass(1500)
                p.save("n-$k-3-hint")
            }
            p.pass(200)
            if (n in setOf(0, 3, 7)) p.save("n-$k-${if (n == 0) 1 else n}-turn")
            if (!move(kind, n)) {
                p.pass(300)
                if (++stuck > 3) stuckNow = true
                if (stuck > 6) {
                    p.save("n-$k-stuck")
                    throw AssertionError("$kind: yurib bo'lmayapti, kartalar ${p.cards()}")
                }
                continue
            }
            n++
            if (n == 2) {
                p.pass(120)
                p.save("n-$k-4-moving")
                // leaving asks nothing and the table waits
                p.back()
                p.until(what = "davom") { p.can("Davom ettirish") || p.app.plays.all.value.isEmpty() }
                if (p.can("Davom ettirish")) p.tap("Davom ettirish") else p.tap("O'ynash")
            }
            assertTrue("$kind tugamayapti", n < 400)
        }
        p.pass(900)
        p.save("n-$k-9-end")
        if (p.can("Keyingi raund")) {
            p.tap("Keyingi raund")
            p.until(60_000, "ikkinchi raund") { p.can("Maslahat") || over() }
        }
    }

    @Test
    fun durak() = play(Kind.DURAK, "Durak", 0, "durak2")

    @Test
    fun durakFour() = play(Kind.DURAK, "Durak", 2, "durak4", 2)

    @Test
    fun o108() = play(Kind.O108, "108", 1, "108")

    @Test
    fun pirra() = play(Kind.PIRRA, "Pirra", 0, "pirra")

    @Test
    @Config(qualifiers = "w320dp-h600dp-xhdpi")
    fun pirraPairsSmall() = play(Kind.PIRRA, "Pirra", 3, "pirra4s")

    @Test
    fun ishon() = play(Kind.ISHON, "Ishonmayman", 1, "ishon")

    @Test
    fun nine() = play(Kind.NINE, "To'qqizlik", 1, "nine")

    @Test
    @Config(qualifiers = "w320dp-h600dp-xhdpi")
    fun nineTwoSmall() = play(Kind.NINE, "To'qqizlik", 0, "nine2s")

    /** Lesson, exercise and the first game of a course, one after another. */
    @Test
    fun course() {
        p.app.prefs.change { it.copy(speed = 2) }
        p.game("Pirra")
        p.tap("Bu o'yinni o'rganish")
        p.pass(500)
        p.tap("Boshlash")
        var n = 0
        while (!p.can("O'qidim")) {
            if (p.can("Davom")) p.tap("Davom") else p.first { it !in setOf("Davom", "O'qidim") }
            p.pass(500)
            if (n++ in 1..5) p.save("c-lesson-$n")
        }
        p.tap("O'qidim")
        p.until(what = "dars yozildi") { p.seen("1 / 9") }
        for (id in listOf("p.2", "o.2", "o.8", "i.2", "d.5")) {
            val step = Curriculum.step(id) ?: error(id)
            if (id != "p.2") runBlocking {
                // everything before this step is done
                val all = Courses.others.values.first { l -> l.any { it.steps.contains(step) } }.flatMap { it.steps }
                all.takeWhile { it.id != id }.forEach { p.app.repo.recordStep(it.id, true, 2, 100) }
            }
            p.tap(when (id[0]) { 'p' -> "Pirra"; 'o' -> "108"; 'i' -> "Ishonmayman"; else -> "Durak" })
            p.pass(500)
            p.tap("Davom etish")
            for (q in 0 until 8) {
                p.until(60_000, "$id savol") { rule.onAllNodes(hasText("${q + 1} / 8")).fetchSemanticsNodes().isNotEmpty() && (p.can("Mumkin") || p.cards().isNotEmpty() || step.gym?.type != GymType.LEGAL && step.gym?.type != GymType.POSSIBLE) }
                p.until(60_000, "$id variantlar") { p.cards().isNotEmpty() || rule.onAllNodes(androidx.compose.ui.test.hasClickAction() and androidx.compose.ui.test.hasText("", substring = true)).fetchSemanticsNodes().size > 1 }
                p.pass(300)
                if (q == 0) p.save("c-$id-question")
                if (step.gym?.type == GymType.LEGAL) {
                    p.press(p.cards()[0])
                    p.tap("Javob")
                } else p.first { it.isNotEmpty() && it != "Davom" }
                p.pass(300)
                if (q == 0) p.save("c-$id-answer")
                p.tap("Davom")
            }
            p.until(what = "$id natija") { runBlocking { p.app.repo.progress.first() }.any { it.stepId == id } }
            p.back()
            p.pass(400)
        }
        assertEquals(1, runBlocking { p.app.repo.progress.first() }.count { it.stepId == "p.1" && it.passed })
    }
}
