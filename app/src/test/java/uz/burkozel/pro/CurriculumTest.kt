package uz.burkozel.pro

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import uz.burkozel.engine.QType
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
                StepKind.LESSON -> assertTrue(s.lesson != 0)
                StepKind.DRILL -> {
                    val d = s.drill
                    assertTrue(d != null && d.types.isNotEmpty() && d.need <= d.count && d.minTricks <= d.maxTricks)
                }
                StepKind.GAME -> {
                    val g = s.game
                    assertTrue(g != null && g.players in 2..4 && g.rounds >= 1)
                    if (g != null) assertFalse(QType.BEST_MOVE in g.quizTypes)
                }
            }
        }
        // every level starts with a lesson
        for (l in Curriculum.levels) assertEquals(StepKind.LESSON, l.steps.first().kind)
    }

    @Test
    fun unlockingIsSequential() {
        val first = Curriculum.allSteps[0].id
        val second = Curriculum.allSteps[1].id
        assertTrue(Curriculum.isUnlocked(first, emptySet()))
        assertFalse(Curriculum.isUnlocked(second, emptySet()))
        assertTrue(Curriculum.isUnlocked(second, setOf(first)))
        assertFalse(Curriculum.isPro(setOf(first)))
        assertTrue(Curriculum.isPro(Curriculum.allSteps.map { it.id }.toSet()))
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
