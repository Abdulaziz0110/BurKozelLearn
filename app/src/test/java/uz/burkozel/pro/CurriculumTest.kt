package uz.burkozel.pro

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import uz.burkozel.engine.QType
import uz.burkozel.games.Kind
import uz.burkozel.pro.ui.play.Exercises
import uz.burkozel.engine.QuestionFactory
import uz.burkozel.engine.Scenarios
import uz.burkozel.pro.data.SettingsEntity
import java.util.Random

class CurriculumTest {
    @Test
    fun stepsAreConsistent() {
        val ids = Curriculum.allSteps.map { it.id }
        assertEquals(ids.size, ids.toSet().size)
        for (s in Curriculum.allSteps) {
            when (s.kind) {
                StepKind.LESSON -> assertTrue(s.lesson)
                StepKind.DRILL -> {
                    val d = s.drill
                    assertTrue(d != null && d.types.isNotEmpty() && d.need <= d.count && d.minTricks <= d.maxTricks)
                }
                StepKind.GYM, StepKind.PLAY -> assertTrue(s.gym != null || s.play != null)
                StepKind.GAME -> {
                    val g = s.game
                    assertTrue(g != null && g.players in 2..4 && g.rounds >= 1)
                    if (g != null) assertFalse(QType.BEST_MOVE in g.quizTypes)
                }
            }
        }
        // every chapter starts with a lesson, and every lesson has its pages
        for (k in Kind.entries) for (l in Courses.of(k)) assertEquals(StepKind.LESSON, l.steps.first().kind)
    }

    private val pages by lazy { Lessons.parse(java.io.File("src/main/assets/lessons.txt").readText()) }

    @Test
    fun lessonsAreComplete() {
        val steps = Kind.entries.flatMap { k -> Courses.of(k).flatMap { it.steps } }
        assertEquals(steps.size, steps.map { it.id }.toSet().size)
        assertEquals(steps.filter { it.kind == StepKind.LESSON }.map { it.id }.toSet(), pages.keys)
        for ((id, l) in pages) {
            assertTrue(id, l.size >= 3)
            // a lesson without a question teaches nothing; the last one before the exam is a list of advice
            assertTrue("$id savolsiz", id == "11.1" || l.any { it.check != null })
            for (s in l) {
                assertTrue("$id ${s.title}: matn uzun", s.text.length < 270)
                s.check?.let { c ->
                    assertTrue("$id ${s.title}", c.right in c.answers.indices && c.answers.size in 2..3 && c.why.isNotEmpty())
                    assertEquals("$id ${s.title}", c.answers.size, c.answers.toSet().size)
                }
            }
        }
    }

    /** Every exercise can be made and has a right answer. */
    @Test
    fun exercisesCanBeMade() {
        val rnd = Random(4)
        for ((_, levels) in Courses.others) for (s in levels.flatMap { it.steps }) {
            val g = s.gym ?: continue
            repeat(if (g.type == GymType.BEST || g.type == GymType.LATE) 2 else 12) {
                val e = Exercises.make(g, rnd)
                if (e.marking) assertTrue(e.mask != 0L) else assertTrue(s.id, e.right.isNotEmpty() && e.right.all { it < e.count })
            }
        }
    }

    @Test
    fun everyDrillTypeCanBeBuilt() {
        val rnd = Random(5)
        for (s in Curriculum.allSteps) {
            val d = s.drill ?: continue
            for (t in d.types) {
                if (t == QType.POINTS_OF_SET || t == QType.BEATS || t == QType.BEST_MOVE) continue
                var ok = false
                repeat(60) {
                    if (ok) return@repeat
                    val tricks = d.minTricks + rnd.nextInt(d.maxTricks - d.minTricks + 1)
                    val g = if (d.endgame) Scenarios.endgame(rnd, d.players) else Scenarios.play(rnd, d.players, false, tricks)
                    if (QuestionFactory.make(t, g.round, 0, rnd) != null) ok = true
                }
                assertTrue("step ${s.id} type $t", ok)
            }
        }
    }

    @Test
    fun freeGameClampsSettings() {
        val spec = Curriculum.freeGame(SettingsEntity(players = 9, teams = true, botLevel = 7, quizRate = 300))
        assertEquals(4, spec.players)
        assertTrue(spec.teams)
        assertEquals(2, spec.botLevel)
        assertEquals(100, spec.quizRate)
        assertEquals(0, spec.rounds)
    }
}
