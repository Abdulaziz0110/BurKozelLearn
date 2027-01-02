package uz.burkozel.pro

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import uz.burkozel.engine.QType
import uz.burkozel.pro.data.GameRecord
import uz.burkozel.pro.data.OnlineGame

/** Walks through the pages and keeps their pictures in build/screens. */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "w393dp-h851dp-xhdpi")
class ScreensTest {
    @get:Rule
    val rule = createAndroidComposeRule<MainActivity>()

    private val p by lazy { Phone(rule) }

    /** Sample data: a few finished steps, answers and games. */
    private fun fill() = runBlocking {
        val r = p.app.repo
        Curriculum.allSteps.take(7).forEachIndexed { i, s -> r.recordStep(s.id, true, 3 - i % 3, 90) }
        QType.entries.forEachIndexed { i, t -> repeat(4 + i) { k -> r.recordAnswer(t, k % 5 != 0) } }
        r.recordOnline(OnlineGame("1", 1_766_600_000_000, "Bobur", true, 8, 12, 5))
        r.recordOnline(OnlineGame("2", 1_766_610_000_000, "Bobur", true, 4, 14, 4))
        r.recordOnline(OnlineGame("3", 1_766_620_000_000, "Bobur", false, 12, 6, 6))
        r.recordOnline(OnlineGame("4", 1_766_630_000_000, "Muhammadali aka", false, 12, 10, 6))
        val s = uz.burkozel.engine.SessionStats()
        s.rounds = 4; s.decisions = 21; s.mistakes = 3; s.lossSum = 14.0; s.myPenalty = 6; s.oppPenalty = 12
        r.recordGame("free", 2, s, true, 1_766_640_000_000)
        r.recordGame("3.3", 2, s, true, 1_766_650_000_000)
    }

    @Test
    fun light() = walk("a", 1)

    @Test
    fun dark() = walk("d", 2)

    @Test
    @Config(qualifiers = "w320dp-h600dp-xhdpi")
    fun small() = walk("s", 1)

    @Test
    @Config(fontScale = 2f)
    fun large() = walk("f", 1)

    private fun walk(k: String, theme: Int) {
        p.app.prefs.change { it.copy(theme = theme) }
        p.pass(1500)
        p.save("$k-01-home")
        p.tap("Natijalar")
        p.save("$k-02-results-empty")
        fill()
        p.pass(800)
        p.save("$k-03-results")
        p.tap("O'rganish")
        p.pass(800)
        p.save("$k-04-learn")
        p.tap("Pirra")
        p.pass(600)
        p.save("$k-04-pirra")
        p.tap("Boshlash")
        p.pass(600)
        p.save("$k-05-step")
        p.back()
        p.pass(400)
        p.tap("O'yin")
        p.game("108")
        p.save("$k-06-page")
        p.press("Qoidalar")
        p.pass(400)
        p.save("$k-06-rules")
        p.back()
        p.back()
        p.pass(300)
        p.press("Sozlamalar")
        p.pass(400)
        p.save("$k-07-settings")
        p.back()
        p.game()
        p.save("$k-10-burkozel")
        p.tap("Yordam")
        p.pass(600)
        p.save("$k-08-help")
        p.back()
        p.pass(400)
        p.back()
        p.pass(300)
        p.tap("Kod yozish")
        p.pass(600)
        p.save("$k-09-name")
    }
}
