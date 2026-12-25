package uz.burkozel.pro

import uz.burkozel.engine.Criteria
import uz.burkozel.engine.QType
import uz.burkozel.pro.data.SettingsEntity

enum class StepKind { LESSON, DRILL, GAME }

/** What the player may see during a game. */
data class Aids(
    val showScore: Boolean,
    val showTracker: Boolean,
    val hints: Boolean,
    val feedback: Boolean,
    val buriedVisible: Boolean = false,
)

/**
 * A drill: [count] questions, [need] correct to pass.
 * memory = history is flashed trick by trick and then hidden (no tracker); otherwise the board and the tracker are shown.
 */
data class DrillSpec(
    val types: List<QType>,
    val count: Int,
    val need: Int,
    val players: Int = 2,
    val minTricks: Int = 2,
    val maxTricks: Int = 6,
    val flashMs: Long = 2200,
    val memory: Boolean = false,
    val endgame: Boolean = false,
)

/** rounds = 0 means play until somebody collects 12 penalty points (kozel). */
data class GameSpec(
    val players: Int,
    val teams: Boolean,
    val botLevel: Int,
    val rounds: Int,
    val aids: Aids,
    val quizTypes: List<QType>,
    val quizRate: Int,
    val minQuestions: Int,
    val criteria: Criteria,
)

class Step(
    val id: String,
    val kind: StepKind,
    val title: Int,
    val lesson: Int = 0,
    val drill: DrillSpec? = null,
    val game: GameSpec? = null,
)

class Level(val number: Int, val title: Int, val subtitle: Int, val steps: List<Step>)

object Curriculum {
    private val FULL = Aids(showScore = true, showTracker = true, hints = true, feedback = true)
    private val COUNT_SELF = Aids(showScore = false, showTracker = true, hints = true, feedback = true)
    private val BLIND = Aids(showScore = false, showTracker = false, hints = true, feedback = true)
    private val EXAM = Aids(showScore = false, showTracker = false, hints = false, feedback = false)

    private val MEMORY_TYPES = listOf(
        QType.MY_POINTS, QType.OPP_POINTS, QType.UNSEEN_HIGH, QType.TRUMPS_UNSEEN, QType.HIDDEN_POINTS,
        QType.MAX_BURIED, QType.NEED_POINTS,
    )
    private val PROB_TYPES = listOf(QType.OPP_TRUMP_PROB, QType.LEAD_BEAT_PROB, QType.TRUMP_STAY)

    val levels: List<Level> = listOf(
        Level(
            1, R.string.lvl1_title, R.string.lvl1_sub, listOf(
                Step("1.1", StepKind.LESSON, R.string.step_lesson, lesson = R.string.lesson_cards),
                Step("1.2", StepKind.DRILL, R.string.step_points_drill, drill = DrillSpec(listOf(QType.POINTS_OF_SET), 10, 9)),
                Step("1.3", StepKind.DRILL, R.string.step_beats_drill, drill = DrillSpec(listOf(QType.BEATS), 10, 9)),
            )
        ),
        Level(
            2, R.string.lvl2_title, R.string.lvl2_sub, listOf(
                Step("2.1", StepKind.LESSON, R.string.step_lesson, lesson = R.string.lesson_flow),
                Step(
                    "2.2", StepKind.GAME, R.string.step_game_helped,
                    game = GameSpec(2, false, 0, 1, FULL, emptyList(), 0, 0, Criteria()),
                ),
            )
        ),
        Level(
            3, R.string.lvl3_title, R.string.lvl3_sub, listOf(
                Step("3.1", StepKind.LESSON, R.string.step_lesson, lesson = R.string.lesson_counting),
                Step(
                    "3.2", StepKind.DRILL, R.string.step_memory_drill,
                    drill = DrillSpec(listOf(QType.MY_POINTS, QType.OPP_POINTS), 8, 7, minTricks = 3, maxTricks = 6, flashMs = 2600),
                ),
                Step(
                    "3.3", StepKind.GAME, R.string.step_game_counting,
                    game = GameSpec(
                        2, false, 1, 2, COUNT_SELF, listOf(QType.MY_POINTS, QType.OPP_POINTS, QType.NEED_POINTS), 35, 5,
                        Criteria(minQuizPercent = 75),
                    ),
                ),
            )
        ),
        Level(
            4, R.string.lvl4_title, R.string.lvl4_sub, listOf(
                Step("4.1", StepKind.LESSON, R.string.step_lesson, lesson = R.string.lesson_high),
                Step(
                    "4.2", StepKind.DRILL, R.string.step_memory_drill,
                    drill = DrillSpec(listOf(QType.UNSEEN_HIGH), 8, 7, minTricks = 4, maxTricks = 8, flashMs = 2200),
                ),
                Step(
                    "4.3", StepKind.GAME, R.string.step_game_blind,
                    game = GameSpec(
                        2, false, 1, 2, BLIND, listOf(QType.UNSEEN_HIGH, QType.MY_POINTS, QType.OPP_POINTS), 35, 5,
                        Criteria(minQuizPercent = 75),
                    ),
                ),
            )
        ),
        Level(
            5, R.string.lvl5_title, R.string.lvl5_sub, listOf(
                Step("5.1", StepKind.LESSON, R.string.step_lesson, lesson = R.string.lesson_trump),
                Step(
                    "5.2", StepKind.DRILL, R.string.step_memory_drill,
                    drill = DrillSpec(listOf(QType.TRUMPS_UNSEEN, QType.TRUMP_STAY), 8, 7, minTricks = 3, maxTricks = 8, flashMs = 2200, memory = true),
                ),
                Step(
                    "5.3", StepKind.DRILL, R.string.step_hidden_drill,
                    drill = DrillSpec(listOf(QType.HIDDEN_RECEIVER), 6, 6, players = 3, minTricks = 5, maxTricks = 9),
                ),
                Step(
                    "5.4", StepKind.GAME, R.string.step_game_blind,
                    game = GameSpec(
                        2, false, 1, 2, BLIND, listOf(QType.TRUMPS_UNSEEN, QType.TRUMP_STAY, QType.HIDDEN_RECEIVER), 35, 5,
                        Criteria(minQuizPercent = 75),
                    ),
                ),
            )
        ),
        Level(
            6, R.string.lvl6_title, R.string.lvl6_sub, listOf(
                Step("6.1", StepKind.LESSON, R.string.step_lesson, lesson = R.string.lesson_prob),
                Step("6.2", StepKind.DRILL, R.string.step_prob_drill, drill = DrillSpec(PROB_TYPES, 10, 8, minTricks = 2, maxTricks = 7)),
                Step(
                    "6.3", StepKind.DRILL, R.string.step_prob_memory,
                    drill = DrillSpec(PROB_TYPES, 8, 6, minTricks = 3, maxTricks = 7, flashMs = 2200, memory = true),
                ),
            )
        ),
        Level(
            7, R.string.lvl7_title, R.string.lvl7_sub, listOf(
                Step("7.1", StepKind.LESSON, R.string.step_lesson, lesson = R.string.lesson_decisions),
                Step("7.2", StepKind.DRILL, R.string.step_decision_drill, drill = DrillSpec(listOf(QType.BEST_MOVE), 8, 6, minTricks = 1, maxTricks = 8)),
                Step(
                    "7.3", StepKind.GAME, R.string.step_game_strong,
                    game = GameSpec(
                        2, false, 2, 2, BLIND, listOf(QType.NEED_POINTS, QType.OPP_TRUMP_PROB, QType.HIDDEN_POINTS), 30, 4,
                        Criteria(minQuizPercent = 70, maxAvgLoss = 2.5),
                    ),
                ),
            )
        ),
        Level(
            8, R.string.lvl8_title, R.string.lvl8_sub, listOf(
                Step("8.1", StepKind.LESSON, R.string.step_lesson, lesson = R.string.lesson_buried),
                Step(
                    "8.2", StepKind.DRILL, R.string.step_memory_drill,
                    drill = DrillSpec(
                        listOf(QType.HIDDEN_POINTS, QType.MAX_BURIED, QType.MY_POINTS), 8, 7, minTricks = 5, maxTricks = 9, flashMs = 2000,
                    ),
                ),
                Step(
                    "8.3", StepKind.GAME, R.string.step_game_blind,
                    game = GameSpec(
                        2, false, 2, 2, BLIND, listOf(QType.HIDDEN_POINTS, QType.MAX_BURIED, QType.OPP_POINTS), 35, 5,
                        Criteria(minQuizPercent = 75, maxAvgLoss = 2.5),
                    ),
                ),
            )
        ),
        Level(
            9, R.string.lvl9_title, R.string.lvl9_sub, listOf(
                Step("9.1", StepKind.LESSON, R.string.step_lesson, lesson = R.string.lesson_endgame),
                Step("9.2", StepKind.DRILL, R.string.step_endgame_drill, drill = DrillSpec(listOf(QType.BEST_MOVE), 8, 6, endgame = true)),
                Step(
                    "9.3", StepKind.GAME, R.string.step_game_three,
                    game = GameSpec(
                        3, false, 2, 2, BLIND, listOf(QType.OPP_TRUMP_PROB, QType.UNSEEN_HIGH, QType.HIDDEN_POINTS, QType.TRUMPS_UNSEEN), 30, 4,
                        Criteria(minQuizPercent = 75, maxAvgLoss = 2.0),
                    ),
                ),
            )
        ),
        Level(
            10, R.string.lvl10_title, R.string.lvl10_sub, listOf(
                Step("10.1", StepKind.LESSON, R.string.step_lesson, lesson = R.string.lesson_teams),
                Step(
                    "10.2", StepKind.GAME, R.string.step_game_teams,
                    game = GameSpec(
                        4, true, 2, 2, BLIND, listOf(QType.MY_POINTS, QType.OPP_POINTS, QType.UNSEEN_HIGH, QType.TRUMPS_UNSEEN), 30, 4,
                        Criteria(minQuizPercent = 75, maxAvgLoss = 2.0),
                    ),
                ),
            )
        ),
        Level(
            11, R.string.lvl11_title, R.string.lvl11_sub, listOf(
                Step("11.1", StepKind.LESSON, R.string.step_lesson, lesson = R.string.lesson_pro),
                Step(
                    "11.2", StepKind.DRILL, R.string.step_exam_memory,
                    drill = DrillSpec(MEMORY_TYPES + PROB_TYPES, 10, 9, minTricks = 6, maxTricks = 10, flashMs = 1500, memory = true),
                ),
                Step(
                    "11.3", StepKind.DRILL, R.string.step_exam_decision,
                    drill = DrillSpec(listOf(QType.BEST_MOVE), 10, 8, minTricks = 2, maxTricks = 9, flashMs = 1500, memory = true),
                ),
                Step(
                    "11.4", StepKind.GAME, R.string.step_exam_game,
                    game = GameSpec(
                        2, false, 2, 3, EXAM, MEMORY_TYPES + PROB_TYPES, 30, 8,
                        Criteria(minQuizPercent = 85, maxAvgLoss = 1.2, notWorseThanOpponents = true),
                    ),
                ),
            )
        ),
    )

    val allSteps: List<Step> = levels.flatMap { it.steps }

    fun step(id: String): Step? = allSteps.firstOrNull { it.id == id }

    fun levelOf(id: String): Level? = levels.firstOrNull { l -> l.steps.any { it.id == id } }

    /** A step is open if every step before it is passed. */
    fun isUnlocked(id: String, passed: Set<String>): Boolean {
        for (s in allSteps) {
            if (s.id == id) return true
            if (s.id !in passed) return false
        }
        return false
    }

    fun isPro(passed: Set<String>): Boolean = allSteps.all { it.id in passed }

    /** Daily practice: the weakest skills (by score) in memory mode. */
    fun daily(weakest: List<QType>): DrillSpec {
        val types = if (weakest.isEmpty()) MEMORY_TYPES + PROB_TYPES else weakest
        return DrillSpec(types, 10, 0, minTricks = 3, maxTricks = 9, flashMs = 1800, memory = true)
    }

    /** Skills that daily practice can train. */
    val trainable: List<QType> = MEMORY_TYPES + PROB_TYPES + QType.BEST_MOVE

    fun freeGame(s: SettingsEntity): GameSpec {
        val players = s.players.coerceIn(2, 4)
        return GameSpec(
            players = players,
            teams = s.teams && players == 4,
            botLevel = s.botLevel.coerceIn(0, 2),
            rounds = 0,
            aids = Aids(s.showScore, s.showTracker, s.hints, s.feedback, s.buriedVisible),
            quizTypes = if (s.quizRate > 0) MEMORY_TYPES + PROB_TYPES else emptyList(),
            quizRate = s.quizRate.coerceIn(0, 100),
            minQuestions = 0,
            criteria = Criteria(),
        )
    }
}
