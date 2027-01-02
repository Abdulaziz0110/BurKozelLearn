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

/** Goes through lessons and exercises with the buttons of the screen. */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "w393dp-h851dp-xhdpi")
class DrillTest {
    @get:Rule
    val rule = createAndroidComposeRule<MainActivity>()

    private val p by lazy { Phone(rule) }

    private fun pass(count: Int) = runBlocking { Curriculum.allSteps.take(count).forEach { p.app.repo.recordStep(it.id, true, 2, 90) } }

    /** Answers everything with the first possible answer; keeps a picture of each kind of page. */
    private fun answer(k: String) {
        val taken = HashSet<String>()
        fun once(n: String) {
            if (taken.add(n)) p.save("$k-$n")
        }
        var asked = 0
        while (true) {
            p.until(90_000, "savol") { p.can("Keyingisi") || p.shows("O'chirish") || p.can("Hammasi chiqib bo'lgan") || p.can("Davom") || p.can("Qaytadan") || p.can("Ha") || p.seen("%") || p.seen("bilan yurish") || p.can("Bot 1") }
            when {
                p.can("Qaytadan") -> {
                    p.pass(600)
                    once("9-done")
                    return
                }
                p.can("Davom") -> {
                    p.pass(500)
                    once("5-answer-$asked")
                    p.tap("Davom")
                }
                p.can("Keyingisi") -> {
                    p.pass(500)
                    once("1-flash")
                    if (p.can("Keyingisi")) p.tap("Keyingisi")
                }
                p.can("Hammasi chiqib bo'lgan") -> {
                    p.pass(300)
                    once("2-cards")
                    p.tap("Hammasi chiqib bo'lgan")
                    asked++
                }
                p.shows("O'chirish") -> {
                    p.tap("2"); p.tap("1")
                    once("3-number")
                    p.tap("Javob")
                    asked++
                }
                else -> {
                    p.pass(300)
                    once("4-choice")
                    val o = listOf("Ha", "Bot 1", "0–20%", "0–10%").firstOrNull { p.can(it) }
                    if (o != null) p.tap(o) else p.first { it.contains("%") || it.contains("bilan yurish") || it.contains("urish") || it.contains("tashlash") || it.contains("almashtirish") || it.contains("Bura") }
                    asked++
                }
            }
        }
    }

    private fun step(done: Int, k: String) {
        pass(done)
        p.tap("O'rganish")
        p.pass(600)
        p.tap(if (done == 0) "Boshlash" else "Davom etish")
        p.pass(400)
        answer(k)
        val id = Curriculum.allSteps[done].id
        p.until(what = "natija") { runBlocking { p.app.repo.progress.first() }.any { it.stepId == id && it.attempts == 1 } }
    }

    /** Turns the pages of a lesson and answers its questions, sometimes wrongly. */
    private fun lesson(k: String) {
        var n = 1
        while (!p.can("O'qidim")) {
            if (p.can("Davom")) {
                p.tap("Davom")
                p.pass(500)
                if (n++ < 9) p.save("$k-$n-page")
            } else p.first { it !in setOf("Davom", "O'qidim") }
            assertTrue(n < 30)
        }
        p.save("$k-last")
        p.tap("O'qidim")
    }

    @Test
    fun lessonThenPoints() {
        p.tap("O'rganish")
        p.tap("Boshlash")
        p.pass(400)
        p.save("l-1-lesson")
        lesson("l")
        p.pass(600)
        p.until(what = "qadam yozildi") { p.seen("1 / 33") }
        p.tap("Davom etish")
        answer("q1")
    }

    @Test
    fun whoBeats() = step(2, "q2")

    @Test
    fun memory() = step(Curriculum.allSteps.indexOfFirst { it.id == "4.2" }, "q3")

    @Test
    fun hiddenCard() = step(Curriculum.allSteps.indexOfFirst { it.id == "5.3" }, "q4")

    @Test
    fun chances() = step(Curriculum.allSteps.indexOfFirst { it.id == "6.2" }, "q5")

    @Test
    fun bestMove() = step(Curriculum.allSteps.indexOfFirst { it.id == "7.2" }, "q6")

    @Test
    fun daily() {
        p.tap("O'rganish")
        p.tap("Kunlik mashq")
        answer("q7")
    }

    /** A game of the course asks questions in the middle and gives a verdict. */
    @Test
    fun courseGameAsks() {
        pass(Curriculum.allSteps.indexOfFirst { it.id == "3.3" })
        p.tap("O'rganish")
        p.pass(600)
        p.tap("Davom etish")
        var asked = 0
        var n = 0
        while (n++ < 400) {
            p.until(60_000, "o'yin") { p.can("Javob") || p.shows("O'chirish") || p.can("Davom") || p.can("Yurish") || p.can("Berk tashlash") || p.can("Keyingi raund") || p.can("Yana o'ynash") || p.cards().isNotEmpty() }
            if (p.can("Yana o'ynash")) break
            when {
                p.can("Davom") -> {
                    p.pass(400)
                    if (asked == 1) p.save("c-2-answer")
                    p.tap("Davom")
                }
                p.shows("O'chirish") -> {
                    p.pass(500)
                    asked++
                    if (asked == 1) p.save("c-1-question")
                    p.tap("7")
                    p.tap("Javob")
                }
                p.can("Keyingi raund") -> p.tap("Keyingi raund")
                p.cards().isNotEmpty() -> {
                    p.burkozelMove()
                    p.pass(300)
                }
            }
        }
        p.pass(1500)
        p.save("c-3-verdict")
        assertTrue(asked > 0)
        assertTrue(p.seen("opshiril"))
    }
}
